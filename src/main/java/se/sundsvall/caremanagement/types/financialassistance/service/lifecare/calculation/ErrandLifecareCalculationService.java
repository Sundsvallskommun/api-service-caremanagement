package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation;

import generated.se.sundsvall.lifecareintegrator.CreateNormCalculationRequest;
import generated.se.sundsvall.lifecareintegrator.NormCalculation;
import generated.se.sundsvall.lifecareintegrator.NormCalculationCatalogue;
import generated.se.sundsvall.lifecareintegrator.NormCalculationCatalogueEntry;
import generated.se.sundsvall.lifecareintegrator.NormCalculationMember;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorErrors;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CalculationDraft;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormPersonRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareCalculationView;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningPreviousCalculation;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareErrand;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareErrandService;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormCalculationRequestMapper.toCreateRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormCalculationRequestMapper.toSave;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormberakningMapper.ROLE_APPLICANT;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormberakningMapper.toLifecareCalculationView;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

/**
 * The errand's normberäkning, kept in Lifecare. careM's draft (filled from the application and SSBTEK) is the working
 * copy until the first save creates the beräkning in Lifecare through lifecare-integrator; the errand then keeps only
 * the reference (lifecareCalculationId). After that Lifecare owns the beräkning, and Lifecare's own summering is the
 * result shown.
 *
 * <p>
 * careM's daily prepare may also create the beräkning (as the normberäkning proposal, through the FamilyCare API).
 * Whichever links first wins; the link is write-once.
 * </p>
 */
@Service
public class ErrandLifecareCalculationService {

	static final String ERROR_ALREADY_LINKED = "Ärendet har redan en normberäkning kopplad. Beräkning %d som just skapades i Lifecare är överflödig – ta bort den i Lifecare och läs om ärendet.";
	static final String ERROR_ALREADY_LINKED_REMOVED = "Ärendet har redan en normberäkning kopplad. Beräkning %d som just skapades i Lifecare var överflödig och är borttagen – läs om ärendet.";
	static final String ERROR_CREATE_UNCERTAIN = "Lifecare svarade inte när normberäkningen sparades. Kontrollera i Lifecare om den finns innan du sparar igen.";
	static final String ERROR_NO_ID = "Normberäkningen sparades i Lifecare men Lifecare svarade utan dess id. Kontrollera i Lifecare innan du sparar igen.";

	private static final Logger LOG = LoggerFactory.getLogger(ErrandLifecareCalculationService.class);
	private static final String ROLE_APPLICANT_IN_LIFECARE = "applicant";

	private final LifecareErrandService errandService;
	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;
	private final NormberakningDraftReader draftReader;
	private final SurplusCalculationRemover surplusRemover;

	ErrandLifecareCalculationService(final LifecareErrandService errandService, final LifecareIntegratorIntegration lifecareIntegratorIntegration, final NormberakningDraftReader draftReader,
		final SurplusCalculationRemover surplusRemover) {
		this.errandService = errandService;
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
		this.draftReader = draftReader;
		this.surplusRemover = surplusRemover;
	}

	/**
	 * The errand's beräkning as it stands in Lifecare, or empty while none has been saved.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the beräkning
	 */
	public Optional<LifecareCalculationView> read(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return errand.calculation().map(calculationId -> toLifecareCalculationView(lifecareIntegratorIntegration.readNormCalculation(municipalityId, errand.errandId(), calculationId)));
	}

	/**
	 * The errand's beräkning as Lifecare prints it; 404 while none is saved there.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the PDF
	 */
	public byte[] pdf(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var calculationId = errand.calculation()
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, "Normberäkningen är inte sparad i Lifecare än."));
		return lifecareIntegratorIntegration.printCalculation(errand.municipalityId(), errand.errandId(), calculationId);
	}

	/**
	 * Saves the beräkning in Lifecare. The first time it is created from careM's draft and the errand is linked to it;
	 * lifecare-integrator places the members, carries their days over from the insats's previous beräkning and counts
	 * it. Once it exists Lifecare owns it and the draft is no longer used: saving again has Lifecare count and save its
	 * own beräkning, which is what finalize (slutlig, after which Lifecare allows no change) needs.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @param  finalize       whether to save it as slutlig
	 * @return                the beräkning as Lifecare counted it
	 */
	public LifecareCalculationView save(final String municipalityId, final String namespace, final String errandId, final boolean finalize) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var linked = errand.calculation();
		if (linked.isPresent()) {
			return toLifecareCalculationView(lifecareIntegratorIntegration.changeNormCalculation(municipalityId, errand.errandId(), linked.get(), toSave(finalize)));
		}
		final var serviceId = errand.requireServiceId();
		final var draft = draftReader.read(errand);
		final var catalogue = Optional.ofNullable(lifecareIntegratorIntegration.readNormCalculationCatalogue(errand.municipalityId(), errand.errandId(), serviceId))
			.orElseGet(NormCalculationCatalogue::new);
		final var created = createInLifecare(errand, serviceId,
			toCreateRequest(draft, normNameOf(catalogue, draft.getNormId()), Optional.ofNullable(catalogue.getIncomeTypes()).orElse(List.of())));
		final var calculationId = Optional.ofNullable(created.getCalculationId())
			.filter(id -> id > 0)
			.orElseThrow(() -> Problem.valueOf(BAD_GATEWAY, ERROR_NO_ID));
		link(errand, calculationId);
		if (!finalize) {
			return toLifecareCalculationView(created);
		}
		// Saved as slutlig only once linked, so a failure here leaves a linked beräkning the caseworker can save again.
		return toLifecareCalculationView(lifecareIntegratorIntegration.changeNormCalculation(municipalityId, errand.errandId(), calculationId, toSave(true)));
	}

	/**
	 * The sökande's beräkning preceding the errand's own period, read from Lifecare. The errand's own period and sökande
	 * are its saved beräkning's, or careM's draft's before that.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the previous beräkning, empty when there is none before the period
	 */
	public Optional<NormberakningPreviousCalculation> readPrevious(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		if (errand.serviceId() == null) {
			return Optional.empty();
		}
		if (errand.calculation().isPresent()) {
			final var own = lifecareIntegratorIntegration.readNormCalculation(municipalityId, errand.errandId(), errand.calculation().get());
			return readPreviousBefore(errand, own.getStartDate(), applicantOf(own));
		}
		final var draft = draftReader.find(errand);
		return readPreviousBefore(errand, draft.map(CalculationDraft::getCalculationFromDate).orElse(null), draft.flatMap(ErrandLifecareCalculationService::applicantOf));
	}

	private Optional<NormberakningPreviousCalculation> readPreviousBefore(final LifecareErrand errand, final LocalDate periodStart, final Optional<String> applicantPartyId) {
		if (periodStart == null || applicantPartyId.isEmpty()) {
			return Optional.empty();
		}
		return lifecareIntegratorIntegration.readPreviousCalculation(errand.municipalityId(), errand.errandId(), applicantPartyId.get(), periodStart.toString().substring(0, 7))
			.map(NormberakningMapper::toPreviousCalculation);
	}

	private static Optional<String> applicantOf(final NormCalculation calculation) {
		return Optional.ofNullable(calculation.getMembers()).orElse(List.of()).stream()
			.filter(member -> ROLE_APPLICANT_IN_LIFECARE.equals(member.getRole()))
			.map(NormCalculationMember::getPartyId)
			.filter(Objects::nonNull)
			.findFirst();
	}

	private static Optional<String> applicantOf(final CalculationDraft draft) {
		return Optional.ofNullable(draft.getPersons()).orElse(List.of()).stream()
			.filter(person -> ROLE_APPLICANT.equals(person.getRole()))
			.map(NormPersonRow::getPartyId)
			.filter(Objects::nonNull)
			.findFirst();
	}

	/** The name of the draft's norm in Lifecare's catalogue for the insats; null keeps Lifecare's proposed norm. */
	private static String normNameOf(final NormCalculationCatalogue catalogue, final Integer normId) {
		if (normId == null) {
			return null;
		}
		return Optional.ofNullable(catalogue.getNorms()).orElse(List.of()).stream()
			.filter(norm -> normId.equals(norm.getId()))
			.map(NormCalculationCatalogueEntry::getName)
			.findFirst()
			.orElse(null);
	}

	/** Creates the beräkning, telling a call Lifecare never answered apart from a refusal. A create is never retried. */
	private NormCalculation createInLifecare(final LifecareErrand errand, final int serviceId, final CreateNormCalculationRequest request) {
		try {
			return Optional.ofNullable(lifecareIntegratorIntegration.createNormCalculation(errand.municipalityId(), errand.errandId(), serviceId, request)).orElseGet(NormCalculation::new);
		} catch (final RuntimeException e) {
			if (LifecareIntegratorErrors.isPassedOn(e)) {
				throw e;
			}
			LOG.warn("Creating the normberäkning on insats {} got no answer ({})", serviceId, e.getClass().getSimpleName());
			throw Problem.valueOf(BAD_GATEWAY, ERROR_CREATE_UNCERTAIN);
		}
	}

	/**
	 * Links the errand to the new beräkning. Without the link the next save would make a second one. When the daily
	 * prepare (or another save) linked its beräkning first, this one is surplus: it is removed from Lifecare, and reading
	 * the errand again is all the caseworker has to do. Should Lifecare refuse the removal, the caseworker is told to
	 * remove it there.
	 */
	private void link(final LifecareErrand errand, final int calculationId) {
		try {
			errandService.linkCalculation(errand, calculationId);
		} catch (final RuntimeException e) {
			if ((e instanceof final ThrowableProblem problem) && (problem.getStatus() == CONFLICT)) {
				if (surplusRemover.remove(errand.municipalityId(), errand.errandId(), calculationId)) {
					throw Problem.valueOf(CONFLICT, ERROR_ALREADY_LINKED_REMOVED.formatted(calculationId));
				}
				throw Problem.valueOf(CONFLICT, ERROR_ALREADY_LINKED.formatted(calculationId));
			}
			LOG.error("Calculation {} was created in Lifecare but errand {} could not be linked to it ({})", calculationId, sanitizeForLogging(errand.errandId()), e.getClass().getSimpleName());
			throw Problem.valueOf(BAD_GATEWAY, "Normberäkningen sparades i Lifecare (beräkning %d) men kunde inte kopplas till ärendet. Spara inte igen – då skapas en beräkning till."
				.formatted(calculationId));
		}
	}
}
