package se.sundsvall.caremanagement.types.financialassistance.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.citizen.service.CitizenService;
import se.sundsvall.caremanagement.core.api.model.PatchErrand;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.decisions.api.model.Decision;
import se.sundsvall.caremanagement.decisions.service.DecisionService;
import se.sundsvall.caremanagement.lifecare.service.CalculationService;
import se.sundsvall.caremanagement.lifecare.service.LifecareCaseService;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationHeader;
import se.sundsvall.caremanagement.lifecare.service.model.PreviousFamily;
import se.sundsvall.caremanagement.lifecare.service.model.PreviousHousehold;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CalculationDraft;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CalculationRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CalculationResponse;
import se.sundsvall.caremanagement.types.financialassistance.api.model.DayCheckBasis;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormHeaderInput;
import se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceLabels;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.SurplusCalculationRemover;
import se.sundsvall.caremanagement.types.financialassistance.service.mapper.CalculationDraftMapper;
import se.sundsvall.caremanagement.types.financialassistance.service.model.DraftChanges;
import se.sundsvall.dept44.problem.Problem;

import static java.lang.Boolean.TRUE;
import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.toSet;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_AWAITING_DECISION;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_SUPPLEMENT_REQUESTED;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.TERMINAL_STATUSES;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

@Service
@Transactional
public class FinancialAssistanceCalculationService {

	private static final Logger LOG = LoggerFactory.getLogger(FinancialAssistanceCalculationService.class);

	static final String WARNING_PREVIOUS_NORM_NOT_AVAILABLE = "Normen i föregående normberäkning (%s) finns inte för ansökningsmånaden – normen är vald efter ansökan, kontrollera den";

	private static final String RECOMMENDATION_TYPE = "RECOMMENDATION";
	private static final String CREATED_BY = "drakel";
	private static final String VALUE_REVIEW_REQUIRED = "REVIEW_REQUIRED";
	private static final String VALUE_OK = "OK";

	private final ErrandService errandService;
	private final FinancialAssistanceRepository financialAssistanceRepository;
	private final CalculationService calculationService;
	private final LifecareCaseService lifecareCaseService;
	private final CitizenService citizenService;
	private final DecisionService decisionService;
	private final WarningService warningService;
	private final DraftService draftService;
	private final CalculationFeeder calculationFeeder;
	private final ApplicationRuleFeeder applicationRuleFeeder;
	private final PeriodRuleFeeder periodRuleFeeder;
	private final IncomeChangeFeeder incomeChangeFeeder;
	private final LateTransferFeeder lateTransferFeeder;
	private final UntransferableIncomeFeeder untransferableIncomeFeeder;
	private final PaymentWarningService paymentWarningService;
	private final LifecareServiceIdService lifecareServiceIdService;
	private final CalculationSyncService calculationSyncService;
	private final EndedErrandGate endedErrandGate;
	private final SurplusCalculationRemover surplusRemover;

	FinancialAssistanceCalculationService(final ErrandService errandService, final FinancialAssistanceRepository financialAssistanceRepository, final CalculationService calculationService,
		final LifecareCaseService lifecareCaseService, final CitizenService citizenService, final DecisionService decisionService, final WarningService warningService,
		final DraftService draftService, final CalculationFeeder calculationFeeder, final ApplicationRuleFeeder applicationRuleFeeder, final PeriodRuleFeeder periodRuleFeeder,
		final IncomeChangeFeeder incomeChangeFeeder, final LateTransferFeeder lateTransferFeeder, final UntransferableIncomeFeeder untransferableIncomeFeeder,
		final PaymentWarningService paymentWarningService, final LifecareServiceIdService lifecareServiceIdService, final CalculationSyncService calculationSyncService,
		final EndedErrandGate endedErrandGate, final SurplusCalculationRemover surplusRemover) {
		this.errandService = errandService;
		this.financialAssistanceRepository = financialAssistanceRepository;
		this.calculationService = calculationService;
		this.lifecareCaseService = lifecareCaseService;
		this.citizenService = citizenService;
		this.decisionService = decisionService;
		this.warningService = warningService;
		this.draftService = draftService;
		this.calculationFeeder = calculationFeeder;
		this.applicationRuleFeeder = applicationRuleFeeder;
		this.periodRuleFeeder = periodRuleFeeder;
		this.incomeChangeFeeder = incomeChangeFeeder;
		this.lateTransferFeeder = lateTransferFeeder;
		this.untransferableIncomeFeeder = untransferableIncomeFeeder;
		this.paymentWarningService = paymentWarningService;
		this.lifecareServiceIdService = lifecareServiceIdService;
		this.calculationSyncService = calculationSyncService;
		this.endedErrandGate = endedErrandGate;
		this.surplusRemover = surplusRemover;
	}

	public CalculationResponse prepareCalculation(final String municipalityId, final String namespace, final CalculationRequest request) {
		// First: a run already on its way must not read, write or move an errand that has ended.
		final var ended = endedErrandGate.endedStatus(municipalityId, namespace, request.getErrandId());
		if (ended.isPresent()) {
			return prepareEndedErrand(request.getErrandId(), ended.get());
		}
		// SSBTEK unread: the business rules say not to run them. A refresh on no incomes would clear transferred rows, and
		// the once-only recommendation would freeze "no warnings" onto an errand nobody checked.
		if (TRUE.equals(request.getSsbtekError())) {
			return prepareAfterReadFailure(municipalityId, namespace, request);
		}
		// Before this transaction's first read: the Lifecare service id is stored in a transaction of its own, and MariaDB
		// refuses a later write from a snapshot older than that row (1020).
		lifecareServiceIdService.currentOrResolve(municipalityId, namespace, request.getErrandId());
		final var input = gather(municipalityId, namespace, request);
		final var previous = previousHousehold(municipalityId, input.errandId(), input.applicant(), input.applicationMonth());
		final var refresh = refreshDraftUnlessSavedInLifecare(municipalityId, input, previous);
		final var rules = ruleWarnings(municipalityId, input, previous, request.getChangeWarnings());
		final var incomeChanges = incomeChanges(municipalityId, input);
		final var response = completeness(municipalityId, request, input, incomeChanges);

		// An income change that could not be checked must not go into the once-only recommendation as "no change".
		if (!incomeChanges.unverified()) {
			recordRecommendationOnce(municipalityId, namespace, input.errandId(), response);
		}
		refresh.ifPresentOrElse(
			draft -> reconcileWithDraft(input, response, draft, rules, incomeChanges),
			() -> {
				reconcileKeepingDraft(input, response, rules, incomeChanges);
				syncWithLifecare(municipalityId, input);
			});
		// Proposed even while the SSBTEK basis is incomplete: what SSBTEK reports later reaches the saved calculation through
		// the sync.
		if (refresh.isPresent()) {
			proposeInLifecare(municipalityId, input);
		}
		warningService.reconcileSsbtekReadFailure(input.errandId(), false);
		paymentWarningService.reconcile(municipalityId, namespace, input.errandId());
		applyCompletenessStatus(municipalityId, namespace, input.errandId(), response.isInformationComplete());
		stampDailyRun(input.errand());
		return response;
	}

	private CalculationResponse prepareEndedErrand(final String errandId, final String status) {
		LOG.info("Errand {} is {} - the prepare run leaves it untouched", sanitizeForLogging(errandId), sanitizeForLogging(status));
		return CalculationResponse.create()
			.withUnhandledIncomes(List.of())
			.withChangeWarnings(List.of())
			.withInformationComplete(false)
			.withMissingIncomeTypes(List.of());
	}

	private CalculationResponse prepareAfterReadFailure(final String municipalityId, final String namespace, final CalculationRequest request) {
		final var errandId = request.getErrandId();
		errandService.readErrand(municipalityId, namespace, errandId);
		final var errand = financialAssistanceRepository.findByErrandId(errandId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, "No financial-assistance errand for id " + errandId));

		warningService.reconcileSsbtekReadFailure(errandId, true);
		applyCompletenessStatus(municipalityId, namespace, errandId, false);
		stampDailyRun(errand);

		LOG.warn("SSBTEK could not be read for errand {} — calculation left untouched, read-failure warning raised and the month counted as incomplete",
			sanitizeForLogging(errandId));

		return CalculationResponse.create()
			.withUnhandledIncomes(List.of())
			.withChangeWarnings(List.of())
			.withInformationComplete(false)
			.withMissingIncomeTypes(List.of());
	}

	private record PrepareInput(String namespace, String errandId, String applicant, Integer applicantAge, YearMonth applicationMonth, String applicationMonthValue,
		String classifiedIncomes, DayCheckBasis dayCheckBasis, FinancialAssistanceEntity errand) {}

	private record DraftRefresh(DraftChanges changes, List<WarningService.WarningInput> expenseWarnings, List<WarningService.WarningInput> housingWarnings,
		List<WarningService.WarningInput> lateTransferWarnings, List<WarningService.WarningInput> untransferableWarnings,
		List<WarningService.WarningInput> duplicateWarnings, List<WarningService.WarningInput> familyWarnings, boolean previousFamilyReadFailed) {

		Set<String> unverifiedTypes() {
			if (previousFamilyReadFailed) {
				return WarningService.PREVIOUS_FAMILY_TYPES;
			}
			return Set.of();
		}
	}

	private record PreviousFamilyRead(PreviousFamily family, boolean failed) {}

	private record RuleWarnings(List<WarningService.WarningInput> questionWarnings,
		List<WarningService.WarningInput> incomeWarnings, List<WarningService.WarningInput> comparisonWarnings, List<WarningService.WarningInput> periodWarnings,
		List<WarningService.WarningInput> processWarnings) {

		List<WarningService.WarningInput> all() {
			return Stream.of(questionWarnings, incomeWarnings, comparisonWarnings, periodWarnings, processWarnings)
				.flatMap(List::stream)
				.toList();
		}
	}

	private record IncomeChanges(List<String> warnings, boolean unverified) {

		static IncomeChanges unverifiedRun() {
			return new IncomeChanges(List.of(), true);
		}

		Set<String> unverifiedTypes() {
			if (unverified) {
				return Set.of(WarningService.TYPE_INCOME_CHANGE);
			}
			return Set.of();
		}
	}

	private PrepareInput gather(final String municipalityId, final String namespace, final CalculationRequest request) {
		final var errandId = request.getErrandId();
		errandService.readErrand(municipalityId, namespace, errandId);

		final var applicant = request.getApplicant();
		final var applicantAge = ageFromPnr(personalNumber(municipalityId, applicant));
		final var applicationMonth = YearMonth.parse(request.getApplicationMonth());
		final var classifiedIncomes = requireClassifiedIncomes(request);
		final var errand = financialAssistanceRepository.findByErrandId(errandId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, "No financial-assistance errand for id " + errandId));

		return new PrepareInput(namespace, errandId, applicant, applicantAge, applicationMonth, request.getApplicationMonth(), classifiedIncomes, request.getDayCheckBasis(), errand);
	}

	private Optional<DraftRefresh> refreshDraftUnlessSavedInLifecare(final String municipalityId, final PrepareInput input, final PreviousHousehold previous) {
		if (input.errand().getLifecareCalculationId() != null) {
			LOG.info("Errand {} has a normberäkning saved in Lifecare — the draft is not refreshed", sanitizeForLogging(input.errandId()));
			return Optional.empty();
		}
		return Optional.of(refreshDraft(municipalityId, input, previous));
	}

	private DraftRefresh refreshDraft(final String municipalityId, final PrepareInput input, final PreviousHousehold previous) {
		final var ssbtekIncomeRows = calculationFeeder.incomeRows(input.errandId(), calculationService.incomeLines(municipalityId, input.errandId(), input.applicant(), input.applicationMonth(), input.classifiedIncomes(), HouseholdPartyService.childNames(
			input.errand())));
		final var applicationIncomes = calculationService.applicationIncomeLines(municipalityId, input.errandId(), input.applicant(), calculationFeeder.applicationIncomes(input.errand()));
		final var incomeRows = Stream.concat(ssbtekIncomeRows.stream(), calculationFeeder.applicationIncomeRows(input.errandId(), applicationIncomes.lines()).stream()).toList();
		final var expenseFeed = calculationFeeder.expenseFeed(municipalityId, input.errandId(), input.errand(),
			previousExpenseAmounts(municipalityId, input.errandId(), input.applicant(), input.applicationMonth()), input.applicantAge());
		final var previousFamilyRead = previousFamily(municipalityId, input.errandId(), input.applicant(), input.applicationMonth());
		final var previousFamily = previousFamilyRead.family();
		final var personRows = calculationFeeder.personRows(municipalityId, input.namespace(), input.errandId(), input.errand(),
			previousPersonAmounts(municipalityId, input.errandId(), input.applicant(), input.applicationMonth()), previousFamily);
		final var norm = calculationService.selectNormId(municipalityId, input.errandId(), input.applicant(), input.applicationMonth(), previousNormNames(previous.norm()),
			normNames(input.errand().getNormType()));
		final var changes = draftService.refresh(input.errandId(), input.applicationMonthValue(), norm.normId(), input.errand().getNormType(),
			personRows, incomeRows, expenseFeed.rows());
		final var familyWarnings = Stream.of(previousFamilyWarnings(input.errand(), previousFamilyRead), previousNormWarnings(previous.norm(), norm))
			.flatMap(List::stream)
			.toList();

		// Both sets come from the transfer's own filter, so the warnings cannot drift from what the draft did.
		final var lateTransferWarnings = lateTransferFeeder.lateTransferWarnings(
			calculationService.lateTransferredComparisonIncomes(municipalityId, input.errandId(), input.applicant(), input.applicationMonth(), input.classifiedIncomes()));
		final var untransferableWarnings = Stream.concat(
			untransferableIncomeFeeder.untransferableIncomeWarnings(
				calculationService.untransferableIncomes(municipalityId, input.errandId(), input.applicant(), input.applicationMonth(), input.classifiedIncomes()),
				HouseholdPartyService.childNames(input.errand())).stream(),
			untransferableIncomeFeeder.untransferableApplicationIncomeWarnings(applicationIncomes.untransferable()).stream())
			.toList();
		// After the merge: a duplicate only exists once the refreshed rows sit beside the caseworker's.
		final var duplicateWarnings = draftService.duplicateIncomeWarnings(input.errandId());
		final var housingWarnings = calculationFeeder.housingDeltaWarnings(municipalityId, input.errand(), previous);
		return new DraftRefresh(changes, expenseFeed.warnings(), housingWarnings, lateTransferWarnings, untransferableWarnings, duplicateWarnings, familyWarnings,
			previousFamilyRead.failed());
	}

	private List<WarningService.WarningInput> previousFamilyWarnings(final FinancialAssistanceEntity errand, final PreviousFamilyRead previousFamilyRead) {
		// An empty family is not evidence that the household matches; the last successful read's warnings stay.
		if (previousFamilyRead.failed()) {
			return List.of();
		}
		return Stream.of(calculationFeeder.familyWarnings(errand, previousFamilyRead.family()),
			calculationFeeder.commonHouseholdCostWarnings(previousFamilyRead.family(), errand))
			.flatMap(List::stream)
			.toList();
	}

	private RuleWarnings ruleWarnings(final String municipalityId, final PrepareInput input, final PreviousHousehold previous, final List<String> processRuleTexts) {
		final var questionWarnings = applicationRuleFeeder.applicationQuestionWarnings(municipalityId, input.errandId(), input.errand());
		final var incomeWarnings = applicationRuleFeeder.incomeComparisonWarnings(municipalityId, input.errand(),
			previousIncomeAmounts(municipalityId, input.errandId(), input.applicant(), input.applicationMonth()));
		final var comparisonWarnings = applicationRuleFeeder.previousCalculationWarnings(municipalityId, input.errand(), previous);
		final var classifiedIncomes = calculationService.classifiedIncomes(input.classifiedIncomes());
		final var periodWarnings = periodRuleFeeder.periodWarnings(municipalityId, input.applicationMonth().minusMonths(1), classifiedIncomes,
			input.dayCheckBasis());
		return new RuleWarnings(questionWarnings, incomeWarnings, comparisonWarnings, periodWarnings, WarningService.toProcessRuleWarnings(processRuleTexts));
	}

	private IncomeChanges incomeChanges(final String municipalityId, final PrepareInput input) {
		try {
			final var previous = lifecareCaseService.previousCalculationIncomeTypeAmounts(municipalityId, input.errandId(), input.applicant(), input.applicationMonth());
			final var current = calculationService.incomeTypeTotals(municipalityId, input.errandId(), input.applicant(), input.applicationMonth(), input.classifiedIncomes());
			return new IncomeChanges(incomeChangeFeeder.incomeChangeWarnings(municipalityId, current, previous), false);
		} catch (final RuntimeException e) {
			// The exception type only: Lifecare's error detail may echo income data.
			LOG.warn("Could not compare the incomes with the previous normberäkning for errand {} ({}) — the income-change warnings are left as they were",
				sanitizeForLogging(input.errandId()), e.getClass().getSimpleName());
			return IncomeChanges.unverifiedRun();
		}
	}

	private static List<WarningService.WarningInput> allWarnings(final DraftRefresh refresh, final RuleWarnings rules) {
		return Stream.of(refresh.expenseWarnings(), refresh.housingWarnings(), rules.questionWarnings(), rules.incomeWarnings(),
			rules.comparisonWarnings(), rules.periodWarnings(), rules.processWarnings(), refresh.lateTransferWarnings(),
			refresh.untransferableWarnings(), refresh.duplicateWarnings(), refresh.familyWarnings())
			.flatMap(List::stream)
			.toList();
	}

	private CalculationResponse completeness(final String municipalityId, final CalculationRequest request, final PrepareInput input, final IncomeChanges incomeChanges) {
		final var completeness = calculationService.completeness(municipalityId, input.errandId(), input.applicant(), input.applicationMonth(), input.classifiedIncomes());
		return CalculationResponse.create()
			.withUnhandledIncomes(ofNullable(request.getUnhandledIncomes()).orElseGet(List::of))
			.withChangeWarnings(incomeChanges.warnings())
			.withInformationComplete(completeness.informationComplete())
			.withMissingIncomeTypes(completeness.missingIncomeTypes());
	}

	private void reconcileWithDraft(final PrepareInput input, final CalculationResponse response, final DraftRefresh refresh, final RuleWarnings rules,
		final IncomeChanges incomeChanges) {
		final var unverified = Stream.of(refresh.unverifiedTypes(), incomeChanges.unverifiedTypes())
			.flatMap(Set::stream)
			.collect(toSet());
		warningService.reconcileCalculationWarnings(input.errandId(), response.getUnhandledIncomes(), response.getChangeWarnings(),
			response.getMissingIncomeTypes(), refresh.changes(), allWarnings(refresh, rules), unverified);
		warningService.reconcileLifecareReadFailure(input.errandId(), WarningService.SOURCE_KEY_LIFECARE_PREVIOUS_FAMILY, refresh.previousFamilyReadFailed());
	}

	private void reconcileKeepingDraft(final PrepareInput input, final CalculationResponse response, final RuleWarnings rules, final IncomeChanges incomeChanges) {
		warningService.reconcileRuleWarnings(input.errandId(), response.getUnhandledIncomes(), response.getChangeWarnings(),
			response.getMissingIncomeTypes(), rules.all(), incomeChanges.unverifiedTypes());
	}

	private void proposeInLifecare(final String municipalityId, final PrepareInput input) {
		final Integer calculationId;
		try {
			calculationId = commitDraft(municipalityId, input);
		} catch (final RuntimeException e) {
			// The exception type only: Lifecare's error detail may echo the calculation body.
			LOG.warn("Could not create the normberäkning proposal in Lifecare for errand {} ({}); the next run tries again",
				sanitizeForLogging(input.errandId()), e.getClass().getSimpleName());
			return;
		}
		// Linked only if absent: the caseworker's first save may have created and linked one meanwhile, and then this
		// run's calculation is surplus.
		if (financialAssistanceRepository.linkLifecareCalculationIfAbsent(input.errandId(), calculationId) == 1) {
			// Keep the loaded entity in step, or the run stamp would save it back unlinked.
			input.errand().setLifecareCalculationId(calculationId);
			calculationSyncService.seedFromProposal(input.errandId(), draftService.allIncomes(input.errandId()));
			LOG.info("Created the normberäkning proposal {} in Lifecare for errand {}", calculationId, sanitizeForLogging(input.errandId()));
			return;
		}
		if (surplusRemover.remove(municipalityId, input.errandId(), calculationId)) {
			LOG.info("Errand {} got a normberäkning linked while the prepare step created Lifecare calculation {}; that calculation was removed",
				sanitizeForLogging(input.errandId()), calculationId);
			return;
		}
		LOG.warn("Errand {} got a normberäkning linked while the prepare step created Lifecare calculation {}; that calculation is left unlinked",
			sanitizeForLogging(input.errandId()), calculationId);
	}

	private Integer commitDraft(final String municipalityId, final PrepareInput input) {
		final var errandId = input.errandId();
		final var header = draftService.header(errandId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, "No draft calculation for errand " + errandId));
		final var incomes = draftService.liveIncomes(errandId).stream().map(CalculationDraftMapper::toEffectiveIncome).toList();
		final var expenses = draftService.liveExpenses(errandId).stream().map(CalculationDraftMapper::toEffectiveExpense).toList();
		final var persons = draftService.livePersons(errandId).stream().map(CalculationDraftMapper::toEffectivePerson).toList();

		final var calculationHeader = new CalculationHeader(header.getNormId(), header.getCalculationFromDate(), header.getCalculationToDate(),
			header.getCalculationDate(), header.getHasCustomHouseholdSize(), header.getHouseholdSize(),
			lifecareServiceIdService.currentOrResolve(municipalityId, input.namespace(), errandId));
		return calculationService.commitEffective(municipalityId, input.errandId(), input.applicant(), input.applicationMonth(), calculationHeader, incomes, expenses, persons);
	}

	private void syncWithLifecare(final String municipalityId, final PrepareInput input) {
		final var header = draftService.header(input.errandId());
		// A calculation created from Draken on a never-prepared errand has no draft period to read it in.
		if (header.isEmpty()) {
			return;
		}
		try {
			final var incomeRows = calculationFeeder.incomeRows(input.errandId(),
				calculationService.incomeLines(municipalityId, input.errandId(), input.applicant(), input.applicationMonth(), input.classifiedIncomes(), HouseholdPartyService.childNames(input.errand())));
			calculationSyncService.recordSsbtek(input.errandId(), incomeRows);
			final var from = ofNullable(header.get().getCalculationFromDate()).orElseGet(() -> input.applicationMonth().atDay(1));
			final var to = ofNullable(header.get().getCalculationToDate()).orElseGet(() -> input.applicationMonth().atEndOfMonth());
			calculationSyncService.reconcileWarnings(municipalityId, input.errandId(), input.applicant(), input.errand().getLifecareCalculationId(), from, to);
		} catch (final RuntimeException e) {
			LOG.warn("Could not compare SSBTEK with the normberäkning in Lifecare for errand {} ({}) — the next run tries again",
				sanitizeForLogging(input.errandId()), e.getClass().getSimpleName());
		}
	}

	private void stampDailyRun(final FinancialAssistanceEntity errand) {
		errand.setLastDailyRunAt(OffsetDateTime.now(ZoneId.systemDefault()));
		financialAssistanceRepository.save(errand);
	}

	private PreviousHousehold previousHousehold(final String municipalityId, final String errandId, final String applicant, final YearMonth applicationMonth) {
		try {
			return lifecareCaseService.previousHousehold(municipalityId, errandId, applicant, applicationMonth);
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the previous calculation household — skipping the household drift check ({})", e.getClass().getSimpleName());
			return PreviousHousehold.empty();
		}
	}

	private PreviousFamilyRead previousFamily(final String municipalityId, final String errandId, final String applicant, final YearMonth applicationMonth) {
		try {
			return new PreviousFamilyRead(lifecareCaseService.previousFamily(municipalityId, errandId, applicant, applicationMonth), false);
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the previous calculation family — the household is taken from the application ({})", e.getClass().getSimpleName());
			return new PreviousFamilyRead(PreviousFamily.empty(), true);
		}
	}

	// FamilyCare's norm names carry the year ("Riksnorm 2025") and the month's catalogue has the new one.
	static List<String> previousNormNames(final String previousNorm) {
		return ofNullable(previousNorm)
			.map(String::strip)
			.map(FinancialAssistanceCalculationService::stripTrailingYear)
			.filter(StringUtils::hasText)
			.map(List::of)
			.orElseGet(List::of);
	}

	private static String stripTrailingYear(final String norm) {
		final var trimmed = norm.stripTrailing();
		if ((trimmed.length() < 4) || !trimmed.substring(trimmed.length() - 4).chars().allMatch(Character::isDigit)) {
			return trimmed;
		}
		return trimmed.substring(0, trimmed.length() - 4).stripTrailing();
	}

	private static List<WarningService.WarningInput> previousNormWarnings(final String previousNorm, final CalculationService.NormChoice norm) {
		if (!StringUtils.hasText(previousNorm) || norm.preferredMatched()) {
			return List.of();
		}
		return List.of(new WarningService.WarningInput(WarningService.TYPE_PREVIOUS_NORM_NOT_AVAILABLE, "previous-norm",
			WARNING_PREVIOUS_NORM_NOT_AVAILABLE.formatted(previousNorm.strip())));
	}

	private Map<String, BigDecimal> previousIncomeAmounts(final String municipalityId, final String errandId, final String applicant, final YearMonth applicationMonth) {
		try {
			return lifecareCaseService.previousCalculationIncomeAmounts(municipalityId, errandId, applicant, applicationMonth);
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the previous calculation income amounts — the income comparison is skipped ({})", e.getClass().getSimpleName());
			return Map.of();
		}
	}

	private Map<String, BigDecimal> previousPersonAmounts(final String municipalityId, final String errandId, final String applicant, final YearMonth applicationMonth) {
		try {
			return lifecareCaseService.previousPersonAmounts(municipalityId, errandId, applicant, applicationMonth);
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the previous calculation person amounts — the person rows get no amount ({})", e.getClass().getSimpleName());
			return Map.of();
		}
	}

	private Map<String, BigDecimal> previousExpenseAmounts(final String municipalityId, final String errandId, final String applicant, final YearMonth applicationMonth) {
		try {
			return lifecareCaseService.previousExpenseAmounts(municipalityId, errandId, applicant, applicationMonth);
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the previous calculation expense amounts — expense history treated as missing ({})", e.getClass().getSimpleName());
			return Map.of();
		}
	}

	private static Integer ageFromPnr(final String personalNumber) {
		final var digits = ofNullable(personalNumber).orElse("").replaceAll("\\D", "");
		if (digits.length() < 8) {
			return null;
		}
		try {
			final var birth = LocalDate.parse(digits.substring(0, 8), DateTimeFormatter.BASIC_ISO_DATE);
			return Period.between(birth, LocalDate.now(ZoneId.systemDefault())).getYears();
		} catch (final RuntimeException e) {
			return null;
		}
	}

	@Transactional(readOnly = true)
	public CalculationDraft getDraft(final String municipalityId, final String namespace, final String errandId) {
		errandService.readErrand(municipalityId, namespace, errandId);
		return draftService.get(errandId);
	}

	public CalculationDraft patchDraftHeader(final String municipalityId, final String namespace, final String errandId, final NormHeaderInput input) {
		errandService.readErrand(municipalityId, namespace, errandId);
		return draftService.patchHeader(errandId, input);
	}

	private static String requireClassifiedIncomes(final CalculationRequest request) {
		return ofNullable(request.getClassifiedIncomes()).filter(StringUtils::hasText)
			.orElseThrow(() -> Problem.valueOf(BAD_REQUEST, "classifiedIncomes is required — the SSBTEK rules is evaluated in the process, not caremanagement"));
	}

	private void recordRecommendationOnce(final String municipalityId, final String namespace, final String errandId, final CalculationResponse response) {
		final var alreadyRecorded = decisionService.readAll(municipalityId, namespace, errandId).stream()
			.anyMatch(decision -> RECOMMENDATION_TYPE.equals(decision.getDecisionType()));
		if (alreadyRecorded) {
			return;
		}

		final var warnings = Stream.of(
			response.getUnhandledIncomes().stream().map("Ej överförd inkomst: "::concat),
			response.getChangeWarnings().stream(),
			response.getMissingIncomeTypes().stream().map("Saknas fortfarande i SSBTEK: "::concat))
			.flatMap(stream -> stream)
			.toList();
		final var header = "Inkomstunderlag förberett (preliminärt – förslaget på normberäkning skapas i Lifecare och uppdateras med det SSBTEK rapporterar senare). ";
		final String description;
		if (warnings.isEmpty()) {
			description = header + "Inga varningar – inkomsterna kunde överföras utan anmärkning.";
		} else {
			description = header + warnings.size() + " varning(ar) att granska:\n" + String.join("\n", warnings);
		}

		final String value;
		if (warnings.isEmpty()) {
			value = VALUE_OK;
		} else {
			value = VALUE_REVIEW_REQUIRED;
		}
		decisionService.create(municipalityId, namespace, errandId, Decision.create()
			.withDecisionType(RECOMMENDATION_TYPE)
			.withValue(value)
			.withDescription(description)
			.withCreatedBy(CREATED_BY));
	}

	private void applyCompletenessStatus(final String municipalityId, final String namespace, final String errandId, final boolean informationComplete) {
		final String target;
		if (informationComplete) {
			target = STATUS_AWAITING_DECISION;
		} else {
			target = STATUS_SUPPLEMENT_REQUESTED;
		}
		final var current = errandService.readErrand(municipalityId, namespace, errandId).getStatus();
		if (current != null && TERMINAL_STATUSES.contains(current)) {
			return;
		}
		if (!target.equals(current)) {
			errandService.updateErrand(municipalityId, namespace, errandId, PatchErrand.create().withStatus(target));
		}
	}

	private String personalNumber(final String municipalityId, final String partyId) {
		return citizenService.getPersonalNumber(municipalityId, partyId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, "No citizen found for partyId " + partyId));
	}

	private static List<String> normNames(final List<String> normTypes) {
		return ofNullable(normTypes).orElseGet(List::of).stream()
			.map(FinancialAssistanceLabels::normTypeDisplayName)
			.filter(StringUtils::hasText)
			.toList();
	}
}
