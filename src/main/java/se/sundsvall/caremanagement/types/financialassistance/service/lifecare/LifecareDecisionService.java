package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.CreateResponse;
import generated.se.sundsvall.lifecareintegrator.DecisionRequest;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorErrors;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionReason;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionSaveRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionType;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionView;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareDecisionMapper.outcomeFor;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareDecisionMapper.toDecisionRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareDecisionMapper.toReasons;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareDecisionMapper.toTypes;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareDecisionMapper.toView;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

/**
 * The errand's beslut, kept in Lifecare through lifecare-integrator. The caseworker's Spara registers it the first time
 * and changes it after that, and the errand keeps only the reference ({@code lifecareDecisionId}), so the same beslut
 * is found and changed again rather than a second one made. Previews and what goes to the applicant are Lifecare's own
 * print of it.
 *
 * <p>
 * The integrator refuses with 422 what Lifecare does not offer on the insats; careM refuses on its own only a
 * beslutstyp
 * whose category it does not register.
 * </p>
 */
@Service
public class LifecareDecisionService {

	static final String ERROR_NOT_SAVED = "Beslutet är inte sparat i Lifecare ännu.";
	static final String ERROR_UNREGISTERED_TYPE = "Beslutstypen \"%s\" kan inte registreras från Drakel ännu. Registrera beslutet direkt i Lifecare.";
	static final String ERROR_CREATE_UNCERTAIN = "Lifecare svarade inte när beslutet sparades. Kontrollera i Lifecare om beslutet finns innan du sparar igen.";
	static final String ERROR_ALREADY_LINKED = "Ärendet har redan ett annat beslut kopplat. Beslut %s som just skapades i Lifecare är överflödigt – makulera det i Lifecare och läs om ärendet.";
	static final String ERROR_LINK_FAILED = "Beslutet sparades i Lifecare (beslut %s) men kunde inte kopplas till ärendet. Spara inte igen – då skapas ett beslut till.";

	private static final Logger LOG = LoggerFactory.getLogger(LifecareDecisionService.class);

	private final LifecareErrandService errandService;
	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;

	LifecareDecisionService(final LifecareErrandService errandService, final LifecareIntegratorIntegration lifecareIntegratorIntegration) {
		this.errandService = errandService;
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
	}

	/**
	 * The errand's beslut as it stands in Lifecare.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the beslut, empty while none has been saved
	 */
	public Optional<LifecareDecisionView> read(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return errand.decision().map(decisionId -> toView(lifecareIntegratorIntegration.readDecision(municipalityId, errand.errandId(), decisionId)));
	}

	/**
	 * The beslutstyper active on the errand's insats, in Lifecare's order.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the beslutstyper
	 */
	public List<LifecareDecisionType> types(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toTypes(lifecareIntegratorIntegration.readDecisionTypes(municipalityId, errand.errandId(), errand.requireServiceId()));
	}

	/**
	 * The orsaker a beslut of the beslutstyp can carry: Lifecare's catalogue, which belongs to the type, not a person.
	 *
	 * @param  municipalityId the municipality
	 * @param  decisionCode   the beslutstyp
	 * @return                the orsaker
	 */
	public List<LifecareDecisionReason> reasons(final String municipalityId, final int decisionCode) {
		return toReasons(lifecareIntegratorIntegration.readDecisionReasons(municipalityId, decisionCode));
	}

	/**
	 * Saves the beslut in Lifecare: registers it the first time and links the errand to it, changes the same beslut every
	 * time after. The beslutsfattare is the caseworker saving it (X-Sent-By). A first save is read with the errand's
	 * normberäkning when one is linked, as Lifecare's calculation view reads it.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @param  request        the beslut
	 * @return                the beslut as it stands in Lifecare after the save
	 */
	public LifecareDecisionView save(final String municipalityId, final String namespace, final String errandId, final LifecareDecisionSaveRequest request) {
		errandService.caller();
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var serviceId = errand.requireServiceId();
		requireRegistrable(municipalityId, errand.errandId(), serviceId, request.decisionCode());
		final var body = toDecisionRequest(request);

		if (errand.decision().isPresent()) {
			final var decisionId = errand.decisionId();
			lifecareIntegratorIntegration.changeDecision(municipalityId, errand.errandId(), decisionId, body);
			return toView(lifecareIntegratorIntegration.readDecision(municipalityId, errand.errandId(), decisionId));
		}
		final var created = createInLifecare(municipalityId, errand.errandId(), serviceId, errand.calculation().orElse(null), body);
		link(errand, created);
		return toView(lifecareIntegratorIntegration.readDecision(municipalityId, errand.errandId(), created));
	}

	/**
	 * The errand's beslut as Lifecare prints it: for the preview and for what is sent to the applicant.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the PDF
	 */
	public byte[] pdf(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var decisionId = errand.decision().orElseThrow(() -> Problem.valueOf(NOT_FOUND, ERROR_NOT_SAVED));
		return lifecareIntegratorIntegration.printDecision(errand.municipalityId(), errand.errandId(), decisionId);
	}

	/**
	 * Refuses a beslutstyp whose category careM does not register. A code the insats does not offer is left to the
	 * integrator, which refuses it.
	 */
	private void requireRegistrable(final String municipalityId, final String errandId, final int serviceId, final int decisionCode) {
		lifecareIntegratorIntegration.readDecisionTypes(municipalityId, errandId, serviceId).stream()
			.filter(type -> Integer.valueOf(decisionCode).equals(type.getCode()))
			.filter(type -> outcomeFor(type.getCategory()).isEmpty())
			.findFirst()
			.ifPresent(type -> {
				throw Problem.valueOf(UNPROCESSABLE_CONTENT, ERROR_UNREGISTERED_TYPE.formatted(type.getName()));
			});
	}

	/**
	 * Registers the beslut. A call Lifecare did not answer may still have written it, and saving again would then make a
	 * second one, so that case is told apart from a plain refusal.
	 */
	private int createInLifecare(final String municipalityId, final String errandId, final int serviceId, final Integer calculationId, final DecisionRequest body) {
		final CreateResponse created;
		try {
			created = lifecareIntegratorIntegration.registerDecision(municipalityId, errandId, serviceId, calculationId, body);
		} catch (final RuntimeException e) {
			if (LifecareIntegratorErrors.isPassedOn(e)) {
				throw e;
			}
			throw Problem.valueOf(BAD_GATEWAY, ERROR_CREATE_UNCERTAIN);
		}
		return Optional.ofNullable(created)
			.map(CreateResponse::getId)
			.filter(id -> id > 0)
			.orElseThrow(() -> Problem.valueOf(BAD_GATEWAY, ERROR_CREATE_UNCERTAIN));
	}

	/** Links the errand to the new beslut. Without the link the next save would make a second beslut. */
	private void link(final LifecareErrand errand, final int decisionId) {
		try {
			errandService.linkDecision(errand, decisionId);
		} catch (final RuntimeException e) {
			if ((e instanceof final ThrowableProblem problem) && (problem.getStatus() == CONFLICT)) {
				// Another save linked its beslut first: this one is surplus in Lifecare, and saving again is safe.
				throw Problem.valueOf(CONFLICT, ERROR_ALREADY_LINKED.formatted(decisionId));
			}
			LOG.error("Beslut {} was created in Lifecare but errand {} could not be linked to it ({})", decisionId, sanitizeForLogging(errand.errandId()), e.getClass().getSimpleName());
			throw Problem.valueOf(BAD_GATEWAY, ERROR_LINK_FAILED.formatted(decisionId));
		}
	}
}
