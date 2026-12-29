package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.CreateResponse;
import generated.se.sundsvall.lifecareintegrator.RegisterPaymentRequest;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentCreated;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentRequest;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.dept44.problem.Problem;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentMapper.toRegisterPaymentRequest;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

/**
 * Registers the caseworker's utbetalning in Lifecare, the register of record, through lifecare-integrator.
 *
 * <p>
 * The create is not idempotent and moves money, so every step leans towards not paying. The integrator refuses what
 * Lifecare does not offer on the insats (422) and a payment Lifecare already holds (409), which is also what makes a
 * retry after an unanswered call safe; both are passed on in its words. A call that got no answer is reported as such,
 * since whether it paid is then unknown; one that never reached Lifecare is said to be safe to try again. It is never
 * retried. Once made, the utbetalning is linked to the errand in the same request.
 * </p>
 */
@Service
public class LifecarePaymentRegistrationService {

	static final String NOTHING_SENT = "Lifecare kunde inte nås just nu och utbetalningen skickades inte. Försök igen om en stund.";
	static final String NO_ANSWER = "Lifecare svarade inte. Kontrollera utbetalningarna i Lifecare innan du försöker igen — en som ändå kom fram känns igen och skapas inte två gånger.";

	private static final Logger LOG = LoggerFactory.getLogger(LifecarePaymentRegistrationService.class);

	private final LifecareErrandService errandService;
	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;
	private final TransactionTemplate transactionTemplate;

	LifecarePaymentRegistrationService(final LifecareErrandService errandService, final LifecareIntegratorIntegration lifecareIntegratorIntegration,
		final PlatformTransactionManager transactionManager) {
		this.errandService = errandService;
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
		this.transactionTemplate = new TransactionTemplate(transactionManager);
	}

	/**
	 * Registers the utbetalning on the errand's insats and links it to the errand.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @param  request        the utbetalning
	 * @return                Lifecare's id for it, and whether the errand points at it
	 */
	public LifecarePaymentCreated register(final String municipalityId, final String namespace, final String errandId, final LifecarePaymentRequest request) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var serviceId = errand.requireServiceId();
		final var body = toRegisterPaymentRequest(request);

		// The create holds the errand's row lock: a double click or a proxy retry waits here until the first one has
		// registered, and the integrator's duplicate check then finds that payment. Linking stays outside, so a link that
		// fails cannot roll back the answer for a payment already made.
		final var lifecareId = transactionTemplate.execute(_ -> {
			errandService.lock(errand);
			return create(municipalityId, errand.errandId(), serviceId, body);
		});
		final var linked = link(errand, lifecareId);
		return new LifecarePaymentCreated(lifecareId, linked);
	}

	private String create(final String municipalityId, final String errandId, final int serviceId, final RegisterPaymentRequest body) {
		final CreateResponse created;
		try {
			created = lifecareIntegratorIntegration.registerPayment(municipalityId, errandId, serviceId, body);
		} catch (final ClientProblem refusal) {
			throw refusal;
		} catch (final CallNotPermittedException _) {
			throw Problem.valueOf(BAD_GATEWAY, NOTHING_SENT);
		} catch (final ServerProblem problem) {
			// The integrator answers 503 when it refused without trying.
			if (problem.getStatus() == SERVICE_UNAVAILABLE) {
				throw Problem.valueOf(BAD_GATEWAY, NOTHING_SENT);
			}
			throw Problem.valueOf(BAD_GATEWAY, NO_ANSWER);
		} catch (final RuntimeException _) {
			throw Problem.valueOf(BAD_GATEWAY, NO_ANSWER);
		}
		// Lifecare answered, so something may have been paid: without an id the caseworker has to look in Lifecare.
		return Optional.ofNullable(created)
			.map(CreateResponse::getId)
			.map(String::valueOf)
			.orElseThrow(() -> Problem.valueOf(BAD_GATEWAY, NO_ANSWER));
	}

	/**
	 * Points the errand at the utbetalning. It is registered already, so a link that does not get through is logged and
	 * reported in the answer rather than raised: raising would invite the caseworker to register it again.
	 */
	private boolean link(final LifecareErrand errand, final String lifecareId) {
		try {
			errandService.linkPayment(errand, lifecareId);
			return true;
		} catch (final RuntimeException e) {
			LOG.error("Lifecare payment {} was registered but errand {} could not be linked to it ({})", lifecareId, sanitizeForLogging(errand.errandId()), e.getClass().getSimpleName());
			return false;
		}
	}
}
