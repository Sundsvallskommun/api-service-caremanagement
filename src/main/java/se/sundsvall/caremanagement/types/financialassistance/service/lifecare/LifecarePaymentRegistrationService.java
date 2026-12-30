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
 * The create moves money and is not idempotent, so it is never retried and every doubtful case leans towards not
 * paying.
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

	public LifecarePaymentCreated register(final String municipalityId, final String namespace, final String errandId, final LifecarePaymentRequest request) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var serviceId = errand.requireServiceId();
		final var body = toRegisterPaymentRequest(request);

		// The row lock makes a double click or proxy retry wait until the first has registered, so the integrator's
		// duplicate check finds it. Linking stays outside, so a failed link cannot roll back the answer for a payment made.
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
		// Lifecare answered, so a payment may exist: without its id the caseworker has to check in Lifecare.
		return Optional.ofNullable(created)
			.map(CreateResponse::getId)
			.map(String::valueOf)
			.orElseThrow(() -> Problem.valueOf(BAD_GATEWAY, NO_ANSWER));
	}

	/** A failed link is reported, not raised: raising would invite the caseworker to register the payment again. */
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
