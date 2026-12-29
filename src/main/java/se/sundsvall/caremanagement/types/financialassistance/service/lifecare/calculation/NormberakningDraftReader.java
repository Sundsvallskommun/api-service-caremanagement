package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.citizen.service.CitizenService;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CalculationDraft;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormPersonRow;
import se.sundsvall.caremanagement.types.financialassistance.service.FinancialAssistanceCalculationService;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareErrand;

import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

/**
 * careM's draft normberäkning, and the personnummer the caseworker identifies a member by. The personnummer are
 * resolved best-effort: a person the citizen service cannot resolve keeps none.
 */
@Component
class NormberakningDraftReader {

	private static final Logger LOG = LoggerFactory.getLogger(NormberakningDraftReader.class);

	private final FinancialAssistanceCalculationService calculationService;
	private final CitizenService citizenService;

	NormberakningDraftReader(final FinancialAssistanceCalculationService calculationService, final CitizenService citizenService) {
		this.calculationService = calculationService;
		this.citizenService = citizenService;
	}

	/**
	 * The draft.
	 *
	 * @param  errand the errand
	 * @return        the draft, 404 when there is none
	 */
	CalculationDraft read(final LifecareErrand errand) {
		return calculationService.getDraft(errand.municipalityId(), errand.namespace(), errand.errandId());
	}

	/**
	 * The draft, best-effort: empty when there is none.
	 *
	 * @param  errand the errand
	 * @return        the draft
	 */
	Optional<CalculationDraft> find(final LifecareErrand errand) {
		try {
			return Optional.ofNullable(read(errand));
		} catch (final RuntimeException e) {
			LOG.info("No draft for errand {} ({})", sanitizeForLogging(errand.errandId()), e.getClass().getSimpleName());
			return Optional.empty();
		}
	}

	/**
	 * The personnummer of the draft's persons.
	 *
	 * @param  errand the errand
	 * @param  draft  the draft
	 * @return        personnummer by partyId
	 */
	Map<String, String> personalNumbersOf(final LifecareErrand errand, final CalculationDraft draft) {
		return personalNumbers(errand.municipalityId(), Optional.ofNullable(draft.getPersons()).orElse(List.of()).stream().map(NormPersonRow::getPartyId).toList());
	}

	/**
	 * The personnummer of the persons.
	 *
	 * @param  municipalityId the municipality
	 * @param  partyIds       the persons' partyIds, null for a person without one
	 * @return                personnummer by partyId
	 */
	Map<String, String> personalNumbers(final String municipalityId, final List<String> partyIds) {
		final var numbers = new LinkedHashMap<String, String>();
		partyIds.stream()
			.filter(Objects::nonNull)
			.distinct()
			.forEach(partyId -> personalNumber(municipalityId, partyId).ifPresent(number -> numbers.put(partyId, number)));
		return Map.copyOf(numbers);
	}

	private Optional<String> personalNumber(final String municipalityId, final String partyId) {
		try {
			return citizenService.getPersonalNumber(municipalityId, partyId);
		} catch (final RuntimeException e) {
			LOG.info("Could not resolve a person's personnummer ({})", e.getClass().getSimpleName());
			return Optional.empty();
		}
	}
}
