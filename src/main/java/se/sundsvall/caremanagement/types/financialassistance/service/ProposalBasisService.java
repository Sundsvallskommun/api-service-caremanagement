package se.sundsvall.caremanagement.types.financialassistance.service;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.lifecare.service.LifecareCaseHistoryService;
import se.sundsvall.caremanagement.lifecare.service.LifecareCaseService;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationView;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CalculationDraft;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;
import se.sundsvall.caremanagement.types.financialassistance.service.mapper.ProposalMapper;

import static java.util.Optional.ofNullable;
import static org.springframework.util.StringUtils.hasText;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

@Service
public class ProposalBasisService {

	private static final Logger LOG = LoggerFactory.getLogger(ProposalBasisService.class);

	public static final String AMOUNT_BASIS_LIFECARE_CALCULATION = "LIFECARE_CALCULATION";

	public static final String AMOUNT_BASIS_ESTIMATE = "ESTIMATE";

	// FamilyCare filters its calculation listing on the calculation date, not the period: October's proposal created
	// on 25 September is dated September.
	static final int SAVED_CALCULATION_WINDOW_MONTHS = 2;

	public static final String EXPLANATION_NO_NORM = "Ingen norm kunde läsas från Lifecare – beloppet kunde inte beräknas.";

	private final ErrandService errandService;
	private final DraftService draftService;
	private final HouseholdPartyService householdPartyService;
	private final LifecareCaseService lifecareCaseService;
	private final LifecareCaseHistoryService lifecareCaseHistoryService;
	private final FinancialAssistanceRepository financialAssistanceRepository;

	ProposalBasisService(final ErrandService errandService, final DraftService draftService, final HouseholdPartyService householdPartyService,
		final LifecareCaseService lifecareCaseService, final LifecareCaseHistoryService lifecareCaseHistoryService,
		final FinancialAssistanceRepository financialAssistanceRepository) {
		this.errandService = errandService;
		this.draftService = draftService;
		this.householdPartyService = householdPartyService;
		this.lifecareCaseService = lifecareCaseService;
		this.lifecareCaseHistoryService = lifecareCaseHistoryService;
		this.financialAssistanceRepository = financialAssistanceRepository;
	}

	public record ProposalBasis(
		CalculationDraft draft,
		HouseholdPartyService.Household household,
		Optional<YearMonth> applicationMonth,
		Optional<BigDecimal> normSum,
		Optional<BigDecimal> estimatedAmount,
		Optional<String> amountBasis,
		Optional<Integer> lifecareServiceId,
		Optional<CalculationView> savedCalculation) {
	}

	@Transactional(readOnly = true)
	public ProposalBasis basis(final String municipalityId, final String namespace, final String errandId) {
		errandService.readErrand(municipalityId, namespace, errandId);
		final var draft = draftService.get(errandId);
		final var household = householdPartyService.household(municipalityId, namespace, errandId);
		final var applicationMonth = ofNullable(draft.getApplicationMonth()).filter(month -> hasText(month)).map(YearMonth::parse);
		final var lifecareServiceId = financialAssistanceRepository.findByErrandId(errandId).map(FinancialAssistanceEntity::getLifecareServiceId);
		final var savedCalculation = household.applicantPartyId()
			.flatMap(applicant -> applicationMonth.flatMap(month -> savedCalculation(municipalityId, errandId, applicant, draft, month)));
		// Once saved, Lifecare's own result wins: it applies the norm and job stimulus that the draft cannot.
		if (savedCalculation.isPresent()) {
			final var calculation = savedCalculation.get();
			return new ProposalBasis(draft, household, applicationMonth, ofNullable(calculation.normSum()).map(BigDecimal::abs), Optional.of(calculation.balance().negate()),
				Optional.of(AMOUNT_BASIS_LIFECARE_CALCULATION), lifecareServiceId, savedCalculation);
		}
		final var normSum = household.applicantPartyId()
			.flatMap(applicant -> applicationMonth.flatMap(month -> previousNormSum(municipalityId, errandId, applicant, month)));
		final var estimatedAmount = normSum.map(norm -> ProposalMapper.estimatedAmount(draft, norm));
		return new ProposalBasis(draft, household, applicationMonth, normSum, estimatedAmount, estimatedAmount.map(amount -> AMOUNT_BASIS_ESTIMATE), lifecareServiceId,
			Optional.empty());
	}

	private Optional<CalculationView> savedCalculation(final String municipalityId, final String errandId, final String applicant,
		final CalculationDraft draft, final YearMonth applicationMonth) {
		final var calculationId = financialAssistanceRepository.findByErrandId(errandId).map(FinancialAssistanceEntity::getLifecareCalculationId);
		if (calculationId.isEmpty()) {
			return Optional.empty();
		}
		final var periodFrom = ofNullable(draft.getCalculationFromDate()).orElseGet(() -> applicationMonth.atDay(1));
		final var periodTo = ofNullable(draft.getCalculationToDate()).orElseGet(applicationMonth::atEndOfMonth);
		final var from = periodFrom.minusMonths(SAVED_CALCULATION_WINDOW_MONTHS);
		final var to = periodTo.plusMonths(SAVED_CALCULATION_WINDOW_MONTHS);
		try {
			final var match = lifecareCaseHistoryService.listCalculations(municipalityId, errandId, applicant, from, to).stream()
				.filter(calculation -> Objects.equals(calculation.id(), calculationId.get()))
				.filter(calculation -> calculation.balance() != null)
				.findFirst();
			if (match.isEmpty()) {
				LOG.warn("Saved Lifecare calculation {} for errand {} was not found between {} and {} — the proposal amount is estimated", calculationId.get(),
					sanitizeForLogging(errandId), from, to);
			}
			return match;
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the saved Lifecare calculation {} for errand {} — the proposal amount is estimated ({})", calculationId.get(),
				sanitizeForLogging(errandId), e.getClass().getSimpleName());
			return Optional.empty();
		}
	}

	private Optional<BigDecimal> previousNormSum(final String municipalityId, final String errandId, final String applicant, final YearMonth applicationMonth) {
		try {
			// FamilyCare carries the norm negated.
			return ofNullable(lifecareCaseService.previousHousehold(municipalityId, errandId, applicant, applicationMonth).normSum()).map(BigDecimal::abs);
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the previous calculation household — the proposal amount is left unknown ({})", e.getClass().getSimpleName());
			return Optional.empty();
		}
	}
}
