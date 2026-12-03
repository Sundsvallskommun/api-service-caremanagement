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
import se.sundsvall.caremanagement.eventlog.spi.LifecareAccessEntry;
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
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareAccessRecorder;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareErrand;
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

/**
 * The financial-assistance calculation pipeline — preparing the draft calculation from the process-classified incomes
 * and posting it to Lifecare as the normberäkning proposal ({@link #prepareCalculation}), and the draft itself
 * (get/patch header). The proposal is linked on the errand as {@code lifecareCalculationId}; from then on the
 * caseworker continues it in Lifecare from Draken through the errand's /lifecare calculation route, which updates that
 * calculation rather than creating another. The errand envelope and its strongly-typed application data stay on the
 * per-resource FinancialAssistanceErrandService / FinancialAssistanceActualisationService /
 * FinancialAssistancePaymentService.
 */
@Service
@Transactional
public class FinancialAssistanceCalculationService {

	private static final Logger LOG = LoggerFactory.getLogger(FinancialAssistanceCalculationService.class);

	static final String WARNING_PREVIOUS_NORM_NOT_AVAILABLE = "Normen i föregående normberäkning (%s) finns inte för ansökningsmånaden – normen är vald efter ansökan, kontrollera den";

	/** Decisions recorded by the automated pipelines, written as the drakel system actor. */
	private static final String RECOMMENDATION_TYPE = "RECOMMENDATION";
	private static final String CREATED_BY = "drakel";
	private static final String VALUE_REVIEW_REQUIRED = "REVIEW_REQUIRED";
	private static final String VALUE_OK = "OK";
	static final String TARGET_CALCULATION = "CALCULATION";
	static final String READ_FOR_PREPARE = "Läste föregående normberäkning och hushåll i Lifecare för beredningen";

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
	private final LifecareAccessRecorder accessRecorder;

	FinancialAssistanceCalculationService(final ErrandService errandService, final FinancialAssistanceRepository financialAssistanceRepository, final CalculationService calculationService,
		final LifecareCaseService lifecareCaseService, final CitizenService citizenService, final DecisionService decisionService, final WarningService warningService,
		final DraftService draftService, final CalculationFeeder calculationFeeder, final ApplicationRuleFeeder applicationRuleFeeder, final PeriodRuleFeeder periodRuleFeeder,
		final IncomeChangeFeeder incomeChangeFeeder, final LateTransferFeeder lateTransferFeeder, final UntransferableIncomeFeeder untransferableIncomeFeeder,
		final PaymentWarningService paymentWarningService, final LifecareServiceIdService lifecareServiceIdService, final CalculationSyncService calculationSyncService,
		final EndedErrandGate endedErrandGate, final SurplusCalculationRemover surplusRemover, final LifecareAccessRecorder accessRecorder) {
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
		this.accessRecorder = accessRecorder;
	}

	/**
	 * Prepare the calculation for the application month from incomes already classified by the operaton rules. The
	 * financial assistance process calls this each daily loop: it reports whether the information is complete (does this
	 * month cover every income type the previous calculation had?), records the income warnings on the errand as a single
	 * {@code Decision(RECOMMENDATION)} the caseworker reviews, and reflects completeness in the errand status
	 * ({@code SUPPLEMENT_REQUESTED} while incomplete, {@code AWAITING_DECISION} when complete).
	 *
	 * <p>
	 * <strong>The first run creates the normberäkning proposal in Lifecare</strong> ({@link #proposeInLifecare}) —
	 * verksamheten wants the caseworker to meet the proposal in Lifecare, not as a careM draft, and the regelverk
	 * creates the normberäkning before SSBTEK is read. It is created even when the SSBTEK basis is still incomplete:
	 * what SSBTEK reports later reaches the saved calculation through {@link #syncWithLifecare}, and what is still
	 * missing stays a {@code MISSING_SSBTEK} warning. (Until 2026-09-25 the proposal waited for completeness, and an
	 * income type SSBTEK never reports — Swish — kept it from ever being created.)
	 *
	 * <p>
	 * <strong>Once the errand carries a {@code lifecareCalculationId}, the Lifecare normberäkning is the truth</strong>,
	 * whether this step or the caseworker (from Draken) created it. careM's draft is no longer refreshed — a
	 * refresh would overwrite nothing the caseworker sees any more, and the warnings it raises would describe a draft
	 * nobody uses. Those draft warnings ({@link WarningService#DRAFT_REFRESH_TYPES}: the new/dropped rows, the expense
	 * feed, the NORM-04 family, the late transfer and the duplicate incomes) are then left exactly as they last were,
	 * neither refreshed nor auto-closed — and so is the housing-cost change, which concerns the calculation's
	 * boendekostnad. Everything that works from SSBTEK and the application continues unchanged: the
	 * completeness verdict, the SSBTEK income warnings and the draft-independent rule warnings, the one-time
	 * {@code RECOMMENDATION} decision (on careM's basis — agreed with Draken), the completeness status, the read-failure
	 * warning, the medsökande payment warning and the daily-run stamp.
	 *
	 * <p>
	 * <strong>SSBTEK keeps reaching the saved normberäkning</strong> ({@link #syncWithLifecare}): each run after the link
	 * records this run's SSBTEK amounts and compares them with the calculation in Lifecare, raising a
	 * {@code SSBTEK_CALCULATION_DIFF} warning per disagreement. The changes are written into the calculation through
	 * ProfessionalWeb on the caseworker's action in Draken — FamilyCare cannot change one — see
	 * {@link CalculationSyncService}.
	 *
	 * <p>
	 * <strong>An errand that has ended is left alone</strong> ({@code TERMINAL_STATUSES}: withdrawn, rejected, closed).
	 * Withdrawing an errand ends its process by message, which takes a moment, and a run that is already on its way must
	 * not read Lifecare for it, write to it, move its status back to {@code AWAITING_DECISION} or
	 * {@code SUPPLEMENT_REQUESTED}, or raise warnings on it. The answer is the same "nothing checked" as after a read
	 * failure — not complete, nothing listed — so the process's task completes cleanly and the instance is left to end on
	 * the message.
	 */
	public CalculationResponse prepareCalculation(final String municipalityId, final String namespace, final CalculationRequest request) {
		// Before anything else, and outside this transaction — see EndedErrandGate.
		final var ended = endedErrandGate.endedStatus(municipalityId, namespace, request.getErrandId());
		if (ended.isPresent()) {
			return prepareEndedErrand(request.getErrandId(), ended.get());
		}
		if (TRUE.equals(request.getSsbtekError())) {
			return prepareAfterReadFailure(municipalityId, namespace, request);
		}
		// Before this transaction's first read: resolving the insats commits it on the errand in a transaction of its own,
		// and doing that after the first read would leave this transaction's snapshot older than the row it later links
		// the normberäkning on — MariaDB 11 refuses that write (1020). Resolved here, commitDraft finds it stored.
		lifecareServiceIdService.currentOrResolve(municipalityId, namespace, request.getErrandId());
		final var input = gather(municipalityId, namespace, request);
		final var previous = previousHousehold(municipalityId, input.errandId(), input.applicant(), input.applicationMonth());
		final var refresh = refreshDraftUnlessSavedInLifecare(municipalityId, input, previous);
		final var rules = ruleWarnings(municipalityId, input, previous, request.getChangeWarnings());
		final var incomeChanges = incomeChanges(municipalityId, input);
		final var response = completeness(municipalityId, request, input, incomeChanges);
		accessRecorder.read(toLifecareErrand(municipalityId, input), TARGET_CALCULATION, READ_FOR_PREPARE);

		// An income change we could not check must not be written into the once-only recommendation as "no change"; the
		// next run that can read the previous normberäkning records it instead.
		if (!incomeChanges.unverified()) {
			recordRecommendationOnce(municipalityId, namespace, input.errandId(), response);
		}
		refresh.ifPresentOrElse(
			draft -> reconcileWithDraft(input, response, draft, rules, incomeChanges),
			() -> {
				reconcileKeepingDraft(input, response, rules, incomeChanges);
				syncWithLifecare(municipalityId, input);
			});
		if (refresh.isPresent()) {
			proposeInLifecare(municipalityId, input);
		}
		// This run read SSBTEK, so any read-failure warning from an earlier run has served its purpose and closes itself.
		warningService.reconcileSsbtekReadFailure(input.errandId(), false);
		// The medsökande / delad utbetalning warning follows the household, independent of the draft.
		paymentWarningService.reconcile(municipalityId, namespace, input.errandId());
		applyCompletenessStatus(municipalityId, namespace, input.errandId(), response.isInformationComplete());
		stampDailyRun(input.errand());
		return response;
	}

	/**
	 * The run for an errand that has ended: nothing is read, written or raised. Not complete, because a month that was
	 * never checked must not report itself as checked and done.
	 */
	private CalculationResponse prepareEndedErrand(final String errandId, final String status) {
		LOG.info("Errand {} is {} - the prepare run leaves it untouched", sanitizeForLogging(errandId), sanitizeForLogging(status));
		return CalculationResponse.create()
			.withUnhandledIncomes(List.of())
			.withChangeWarnings(List.of())
			.withInformationComplete(false)
			.withMissingIncomeTypes(List.of());
	}

	/**
	 * The run where SSBTEK could not be read. Verksamhetens regelverk is explicit: do not run the rules, and tell the
	 * handläggare a retry is coming. So the draft is not refreshed (an empty income feed would clear rows the previous run
	 * transferred) and no recommendation is recorded (it is written once and would freeze "no warnings" onto an errand we
	 * never managed to check). The status follows the month as incomplete, as when SSBTEK income is missing, so the
	 * errand reaches a status the caseworker can decide in. The read-failure warning closes itself on the next run that
	 * succeeds.
	 */
	private CalculationResponse prepareAfterReadFailure(final String municipalityId, final String namespace, final CalculationRequest request) {
		final var errandId = request.getErrandId();
		errandService.readErrand(municipalityId, namespace, errandId); // scope check (404 when missing)
		final var errand = financialAssistanceRepository.findByErrandId(errandId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, "No financial-assistance errand for id " + errandId));

		warningService.reconcileSsbtekReadFailure(errandId, true);
		applyCompletenessStatus(municipalityId, namespace, errandId, false);
		stampDailyRun(errand);

		LOG.warn("SSBTEK could not be read for errand {} — calculation left untouched, read-failure warning raised and the month counted as incomplete",
			sanitizeForLogging(errandId));

		// Not complete: a month we could not check must never report itself as checked and done.
		return CalculationResponse.create()
			.withUnhandledIncomes(List.of())
			.withChangeWarnings(List.of())
			.withInformationComplete(false)
			.withMissingIncomeTypes(List.of());
	}

	/**
	 * What one prepare run works from: the request's identifiers plus the errand it targets. The applicant is the
	 * partyId the Lifecare reads take; only the age is derived from the personnummer, which is not kept. The month is
	 * kept both parsed (for the Lifecare reads) and verbatim (the draft header stores the request's own string).
	 */
	private record PrepareInput(String namespace, String errandId, String applicant, Integer applicantAge, YearMonth applicationMonth, String applicationMonthValue,
		String classifiedIncomes, DayCheckBasis dayCheckBasis, FinancialAssistanceEntity errand) {}

	/**
	 * What refreshing the draft produced: the per-row changes to reconcile, and the warnings the refresh raised — the
	 * expense feed, the housing-cost change, the late comparison-period transfer, the incomes no Lifecare type could take,
	 * the duplicate incomes and the NORM-04 family. All of them are {@link WarningService#DRAFT_REFRESH_TYPES}.
	 */
	private record DraftRefresh(DraftChanges changes, List<WarningService.WarningInput> expenseWarnings, List<WarningService.WarningInput> housingWarnings,
		List<WarningService.WarningInput> lateTransferWarnings, List<WarningService.WarningInput> untransferableWarnings,
		List<WarningService.WarningInput> duplicateWarnings, List<WarningService.WarningInput> familyWarnings, boolean previousFamilyReadFailed) {

		/** The warning types this refresh could not verify — a Lifecare read they depend on failed — and so must not close. */
		Set<String> unverifiedTypes() {
			if (previousFamilyReadFailed) {
				return WarningService.PREVIOUS_FAMILY_TYPES;
			}
			return Set.of();
		}
	}

	/**
	 * The previous normberäkning's family, and whether reading it failed — a failed read must not be taken for "no
	 * previous calculation", or the NORM-04 warnings would be auto-closed.
	 */
	private record PreviousFamilyRead(PreviousFamily family, boolean failed) {}

	/**
	 * The warnings that do not depend on careM's draft — the återansökan application rules, the
	 * income/household comparisons against the previous normberäkning, the SSBTEK period check and the rule warnings the
	 * process sent. Evaluated on every
	 * successful run, whether or not the draft is refreshed.
	 */
	private record RuleWarnings(List<WarningService.WarningInput> questionWarnings,
		List<WarningService.WarningInput> incomeWarnings, List<WarningService.WarningInput> comparisonWarnings, List<WarningService.WarningInput> periodWarnings,
		List<WarningService.WarningInput> processWarnings) {

		List<WarningService.WarningInput> all() {
			return Stream.of(questionWarnings, incomeWarnings, comparisonWarnings, periodWarnings, processWarnings)
				.flatMap(List::stream)
				.toList();
		}
	}

	/**
	 * The {@code INCOME_CHANGE} texts of this run — this month's transfer per income type against the previous
	 * normberäkning — and whether they could not be worked out because a Lifecare read failed. An unverified run has no
	 * texts, and its {@code INCOME_CHANGE} warnings are left exactly as the last successful run left them.
	 */
	private record IncomeChanges(List<String> warnings, boolean unverified) {

		static IncomeChanges unverifiedRun() {
			return new IncomeChanges(List.of(), true);
		}

		/** The warning types this run could not verify, and so must not close. */
		Set<String> unverifiedTypes() {
			if (unverified) {
				return Set.of(WarningService.TYPE_INCOME_CHANGE);
			}
			return Set.of();
		}
	}

	/**
	 * Resolve everything the run needs before any work is done: the errand is scope-checked (404 outside this
	 * namespace/municipality), the applicant's age read off the personnummer behind the party id — the one lookup a
	 * prepare run makes — and the classified incomes required —
	 * the SSBTEK rules are evaluated in the process, not here.
	 */
	private PrepareInput gather(final String municipalityId, final String namespace, final CalculationRequest request) {
		final var errandId = request.getErrandId(); // required + UUID-validated on CalculationRequest (bean validation)
		errandService.readErrand(municipalityId, namespace, errandId); // scope check (404 when missing)

		// Validated in this order so the caller gets the most specific rejection first: an unresolvable applicant, then a
		// missing classifiedIncomes, then a missing typed errand.
		final var applicant = request.getApplicant();
		final var applicantAge = ageFromPnr(personalNumber(municipalityId, applicant));
		final var applicationMonth = YearMonth.parse(request.getApplicationMonth());
		final var classifiedIncomes = requireClassifiedIncomes(request);
		final var errand = financialAssistanceRepository.findByErrandId(errandId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, "No financial-assistance errand for id " + errandId));

		return new PrepareInput(namespace, errandId, applicant, applicantAge, applicationMonth, request.getApplicationMonth(), classifiedIncomes, request.getDayCheckBasis(), errand);
	}

	/**
	 * The draft refresh, unless the caseworker has already saved the normberäkning in Lifecare (the errand carries a
	 * {@code lifecareCalculationId}) — from then on the Lifecare calculation is the truth and the draft stays as it is.
	 */
	private Optional<DraftRefresh> refreshDraftUnlessSavedInLifecare(final String municipalityId, final PrepareInput input, final PreviousHousehold previous) {
		if (input.errand().getLifecareCalculationId() != null) {
			LOG.info("Errand {} has a normberäkning saved in Lifecare — the draft is not refreshed", sanitizeForLogging(input.errandId()));
			return Optional.empty();
		}
		return Optional.of(refreshDraft(municipalityId, input, previous));
	}

	/**
	 * Compute the fresh process rows for the three sections, then merge them into the editable draft (the merge keeps the
	 * caseworker's values + soft-deletes; only the process columns are refreshed). The expense feed, the family
	 * comparison, the late transfer and the duplicate check also raise the draft warnings reconciled in
	 * {@link #reconcileWithDraft}.
	 */
	private DraftRefresh refreshDraft(final String municipalityId, final PrepareInput input, final PreviousHousehold previous) {
		final var ssbtekIncomeRows = calculationFeeder.incomeRows(input.errandId(), calculationService.incomeLines(municipalityId, input.errandId(), input.applicant(), input.applicationMonth(), input.classifiedIncomes(), HouseholdPartyService.childNames(
			input.errand())));
		// What the applicant declared — Swish, lön, tjänstepension and the rest SSBTEK never reports — goes into the draft
		// too, as rows of its own; the regelverk's e-ansökan table places each of them on a normberäkning income type.
		final var applicationIncomes = calculationService.applicationIncomeLines(municipalityId, input.errandId(), input.applicant(), calculationFeeder.applicationIncomes(input.errand()));
		final var incomeRows = Stream.concat(ssbtekIncomeRows.stream(), calculationFeeder.applicationIncomeRows(input.errandId(), applicationIncomes.lines()).stream()).toList();
		final var expenseFeed = calculationFeeder.expenseFeed(municipalityId, input.errandId(), input.errand(),
			previousExpenseAmounts(municipalityId, input.errandId(), input.applicant(), input.applicationMonth()), input.applicantAge());
		// NORM-04: norm, familj and gemensamma kostnader come from the previous normberäkning (regelverk återansökan);
		// the application only fills in what FamilyCare's read model lacks, and the rest is flagged.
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

		// The one rule that both moves money and warns: a comparison-period income last month's calculation never took,
		// which the transfer above has just picked up. The set comes from the transfer's own filter, not a second
		// reading of the rule, so the warning cannot claim something the draft did not do.
		final var lateTransferWarnings = lateTransferFeeder.lateTransferWarnings(
			calculationService.lateTransferredComparisonIncomes(municipalityId, input.errandId(), input.applicant(), input.applicationMonth(), input.classifiedIncomes()));
		// An income the rules transfer but no Lifecare income type can take is missing from the rows above. Named here,
		// from the transfer's own filter, so the draft never silently lacks an income the regelverk says to count.
		final var untransferableWarnings = Stream.concat(
			untransferableIncomeFeeder.untransferableIncomeWarnings(
				calculationService.untransferableIncomes(municipalityId, input.errandId(), input.applicant(), input.applicationMonth(), input.classifiedIncomes()),
				HouseholdPartyService.childNames(input.errand())).stream(),
			untransferableIncomeFeeder.untransferableApplicationIncomeWarnings(applicationIncomes.untransferable()).stream())
			.toList();
		// Read after the merge, not before: the duplicate only exists once the refreshed process rows sit alongside
		// whatever the caseworker has added by hand.
		final var duplicateWarnings = draftService.duplicateIncomeWarnings(input.errandId());
		// The housing-cost change is frozen with the draft: it is about the calculation's boendekostnad, which the
		// caseworker owns in Lifecare once the normberäkning is saved there.
		final var housingWarnings = calculationFeeder.housingDeltaWarnings(municipalityId, input.errand(), previous);
		return new DraftRefresh(changes, expenseFeed.warnings(), housingWarnings, lateTransferWarnings, untransferableWarnings, duplicateWarnings, familyWarnings,
			previousFamilyRead.failed());
	}

	/**
	 * The NORM-04 family warnings — none when the previous family could not be read: an empty family is not evidence that
	 * the household matches, so the warnings from the last successful read are left as they were (see
	 * {@link DraftRefresh#unverifiedTypes()}).
	 */
	private List<WarningService.WarningInput> previousFamilyWarnings(final FinancialAssistanceEntity errand, final PreviousFamilyRead previousFamilyRead) {
		if (previousFamilyRead.failed()) {
			return List.of();
		}
		return Stream.of(calculationFeeder.familyWarnings(errand, previousFamilyRead.family()),
			calculationFeeder.commonHouseholdCostWarnings(previousFamilyRead.family(), errand))
			.flatMap(List::stream)
			.toList();
	}

	/**
	 * The warnings that follow from SSBTEK and the application rather than from careM's draft — evaluated on every
	 * successful run, including one where the draft is no longer refreshed.
	 */
	private RuleWarnings ruleWarnings(final String municipalityId, final PrepareInput input, final PreviousHousehold previous, final List<String> processRuleTexts) {
		// The verksamhet's återansökan regelverk, evaluated in the engine: the warnings that follow from the answers in
		// the application, the income comparison against the previous normberäkning, and the children/household-count/norm
		// comparisons against it.
		final var questionWarnings = applicationRuleFeeder.applicationQuestionWarnings(municipalityId, input.errandId(), input.errand());
		final var incomeWarnings = applicationRuleFeeder.incomeComparisonWarnings(municipalityId, input.errand(),
			previousIncomeAmounts(municipalityId, input.errandId(), input.applicant(), input.applicationMonth()));
		final var comparisonWarnings = applicationRuleFeeder.previousCalculationWarnings(municipalityId, input.errand(), previous);
		// Parsed once and handed to both feeders below.
		final var classifiedIncomes = calculationService.classifiedIncomes(input.classifiedIncomes());
		// The SSBTEK period check (rakel-eb-periodkontroll): the dagersättning day check for aktivitetsstöd/etablerings-/
		// utvecklingsersättning, gated on AF's ekonomiska beslut and FK's 450 days. The control month is the month
		// before the application month - the SSBTEK kontrollperiod.
		final var periodWarnings = periodRuleFeeder.periodWarnings(municipalityId, input.applicationMonth().minusMonths(1), classifiedIncomes,
			input.dayCheckBasis());
		return new RuleWarnings(questionWarnings, incomeWarnings, comparisonWarnings, periodWarnings, WarningService.toProcessRuleWarnings(processRuleTexts));
	}

	/**
	 * The income-change comparison (verksamhetens G4: the previous month is the previous normberäkning): this month's
	 * transfer per income type against the previous normberäkning's, see {@link IncomeChangeFeeder}. The request's
	 * {@code changeWarnings} take no part in it. No previous normberäkning (a nyansökan) means nothing to compare
	 * and no warnings; a Lifecare read that fails means the comparison is unverified, which is not the same thing — the
	 * warnings from the last successful run are then left alone rather than auto-closed.
	 */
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

	/**
	 * Every warning of a run that refreshed the draft, in the order the reconcile has always received them — the order
	 * new warnings are created in.
	 */
	private static List<WarningService.WarningInput> allWarnings(final DraftRefresh refresh, final RuleWarnings rules) {
		return Stream.of(refresh.expenseWarnings(), refresh.housingWarnings(), rules.questionWarnings(), rules.incomeWarnings(),
			rules.comparisonWarnings(), rules.periodWarnings(), rules.processWarnings(), refresh.lateTransferWarnings(),
			refresh.untransferableWarnings(), refresh.duplicateWarnings(), refresh.familyWarnings())
			.flatMap(List::stream)
			.toList();
	}

	/**
	 * The verdict the process asked for: does this month cover every income type the previous calculation had? The
	 * change warnings are careM's own ({@link #incomeChanges}); the request's {@code changeWarnings} are the process's rule
	 * warnings, stored as {@code PROCESS_RULE}.
	 */
	private CalculationResponse completeness(final String municipalityId, final CalculationRequest request, final PrepareInput input, final IncomeChanges incomeChanges) {
		final var completeness = calculationService.completeness(municipalityId, input.errandId(), input.applicant(), input.applicationMonth(), input.classifiedIncomes());
		return CalculationResponse.create()
			.withUnhandledIncomes(ofNullable(request.getUnhandledIncomes()).orElseGet(List::of))
			.withChangeWarnings(incomeChanges.warnings())
			.withInformationComplete(completeness.informationComplete())
			.withMissingIncomeTypes(completeness.missingIncomeTypes());
	}

	/**
	 * Reconcile every calculation warning of a run that refreshed the draft — except those a failed Lifecare read left
	 * unverified — and raise or close the previous-family read-failure warning.
	 */
	private void reconcileWithDraft(final PrepareInput input, final CalculationResponse response, final DraftRefresh refresh, final RuleWarnings rules,
		final IncomeChanges incomeChanges) {
		final var unverified = Stream.of(refresh.unverifiedTypes(), incomeChanges.unverifiedTypes())
			.flatMap(Set::stream)
			.collect(toSet());
		warningService.reconcileCalculationWarnings(input.errandId(), response.getUnhandledIncomes(), response.getChangeWarnings(),
			response.getMissingIncomeTypes(), refresh.changes(), allWarnings(refresh, rules), unverified);
		warningService.reconcileLifecareReadFailure(input.errandId(), WarningService.SOURCE_KEY_LIFECARE_PREVIOUS_FAMILY, refresh.previousFamilyReadFailed());
	}

	/**
	 * Reconcile the warnings of a run that did not refresh the draft (the normberäkning is saved in Lifecare): only the
	 * SSBTEK income warnings and the rule warnings — the draft warnings stay as they last were.
	 */
	private void reconcileKeepingDraft(final PrepareInput input, final CalculationResponse response, final RuleWarnings rules, final IncomeChanges incomeChanges) {
		warningService.reconcileRuleWarnings(input.errandId(), response.getUnhandledIncomes(), response.getChangeWarnings(),
			response.getMissingIncomeTypes(), rules.all(), incomeChanges.unverifiedTypes());
	}

	/**
	 * Post the refreshed draft to Lifecare as the normberäkning proposal and link it on the errand. Best-effort: a
	 * failed create leaves the errand without a link, and the next daily run — or the caseworker saving from Draken —
	 * creates it instead, so a Lifecare outage never wedges the process.
	 *
	 * <p>
	 * The link is conditional ({@link FinancialAssistanceRepository#linkLifecareCalculationIfAbsent}): the caseworker's
	 * first save through the errand's /lifecare calculation route creates a calculation when the errand has none, so the
	 * two can race. Whichever links first wins. When this run loses, its calculation is removed from Lifecare again
	 * ({@link SurplusCalculationRemover}, through ProfessionalWeb since FamilyCare has no delete); should the removal
	 * fail, it stays in Lifecare unlinked and the warning below is the trace of it.
	 */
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
		accessRecorder.written(toLifecareErrand(municipalityId, input), LifecareAccessEntry.CREATE, TARGET_CALCULATION, "Skapade förslaget på normberäkning i Lifecare",
			String.valueOf(calculationId));
		if (financialAssistanceRepository.linkLifecareCalculationIfAbsent(input.errandId(), calculationId) == 1) {
			// Keep the loaded entity in step with the row, so nothing later in this run treats the errand as unlinked.
			input.errand().setLifecareCalculationId(calculationId);
			// What was just posted is what the system wrote: the baseline later SSBTEK changes are measured against.
			calculationSyncService.seedFromProposal(input.errandId(), draftService.allIncomes(input.errandId()));
			LOG.info("Created the normberäkning proposal {} in Lifecare for errand {}", calculationId, sanitizeForLogging(input.errandId()));
			return;
		}
		if (surplusRemover.remove(input.errandId(), calculationId)) {
			accessRecorder.written(toLifecareErrand(municipalityId, input), LifecareAccessEntry.DELETE, TARGET_CALCULATION, "Tog bort en överflödig normberäkning i Lifecare",
				String.valueOf(calculationId));
			LOG.info("Errand {} got a normberäkning linked while the prepare step created Lifecare calculation {}; that calculation was removed",
				sanitizeForLogging(input.errandId()), calculationId);
			return;
		}
		LOG.warn("Errand {} got a normberäkning linked while the prepare step created Lifecare calculation {}; that calculation is left unlinked",
			sanitizeForLogging(input.errandId()), calculationId);
	}

	private static LifecareErrand toLifecareErrand(final String municipalityId, final PrepareInput input) {
		return LifecareErrand.create(municipalityId, input.namespace(), input.errandId());
	}

	/** The draft's effective rows (live, not soft-deleted), posted to Lifecare FamilyCare. Returns the calculation id. */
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

	/**
	 * Record this run's SSBTEK amounts against the normberäkning saved in Lifecare and compare the two. The income rows
	 * are computed exactly as the draft refresh computes them, but are not merged into the frozen draft. Best-effort: a
	 * Lifecare read failing here must not fail the rest of the run, so it is logged and the warnings are left as they
	 * were.
	 */
	private void syncWithLifecare(final String municipalityId, final PrepareInput input) {
		final var header = draftService.header(input.errandId());
		if (header.isEmpty()) {
			// The sync rows hang off the draft; without one (a caseworker-created calculation on a never-prepared errand)
			// there is no period to read the calculation in and nothing to record against.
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

	/** Stamp the errand with this daily-loop run so Draken can show "last checked" and ops can spot stale loops. */
	private void stampDailyRun(final FinancialAssistanceEntity errand) {
		errand.setLastDailyRunAt(OffsetDateTime.now(ZoneId.systemDefault()));
		financialAssistanceRepository.save(errand);
	}

	/** The previous calculation household, best-effort — a failed Lifecare read degrades to "no previous household". */
	private PreviousHousehold previousHousehold(final String municipalityId, final String errandId, final String applicant, final YearMonth applicationMonth) {
		try {
			return lifecareCaseService.previousHousehold(municipalityId, errandId, applicant, applicationMonth);
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the previous calculation household — skipping the household drift check ({})", e.getClass().getSimpleName());
			return PreviousHousehold.empty();
		}
	}

	/**
	 * The previous calculation's family, best-effort — a failed Lifecare read leaves the household to the application and
	 * is reported as failed, so the NORM-04 warnings are not closed on the strength of a read that never happened.
	 */
	private PreviousFamilyRead previousFamily(final String municipalityId, final String errandId, final String applicant, final YearMonth applicationMonth) {
		try {
			return new PreviousFamilyRead(lifecareCaseService.previousFamily(municipalityId, errandId, applicant, applicationMonth), false);
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the previous calculation family — the household is taken from the application ({})", e.getClass().getSimpleName());
			return new PreviousFamilyRead(PreviousFamily.empty(), true);
		}
	}

	/**
	 * The previous calculation's norm as a name to match the month's norms on: FamilyCare names carry the year
	 * (“Riksnorm 2025”) and the month's catalogue has the new one (“Riksnorm 2026”), so the year is dropped.
	 */
	static List<String> previousNormNames(final String previousNorm) {
		return ofNullable(previousNorm)
			.map(String::strip)
			.map(FinancialAssistanceCalculationService::stripTrailingYear)
			.filter(StringUtils::hasText)
			.map(List::of)
			.orElseGet(List::of);
	}

	/** Drops a trailing four-digit year (and the whitespace before it) from a norm name, without a backtracking regex. */
	private static String stripTrailingYear(final String norm) {
		final var trimmed = norm.stripTrailing();
		if ((trimmed.length() < 4) || !trimmed.substring(trimmed.length() - 4).chars().allMatch(Character::isDigit)) {
			return trimmed;
		}
		return trimmed.substring(0, trimmed.length() - 4).stripTrailing();
	}

	/** A previous norm the month's catalogue does not offer: the norm was chosen from the application instead. */
	private static List<WarningService.WarningInput> previousNormWarnings(final String previousNorm, final CalculationService.NormChoice norm) {
		if (!StringUtils.hasText(previousNorm) || norm.preferredMatched()) {
			return List.of();
		}
		return List.of(new WarningService.WarningInput(WarningService.TYPE_PREVIOUS_NORM_NOT_AVAILABLE, "previous-norm",
			WARNING_PREVIOUS_NORM_NOT_AVAILABLE.formatted(previousNorm.strip())));
	}

	/** The previous calculation's per-income-type amounts, best-effort — a failed Lifecare read degrades to none. */
	private Map<String, BigDecimal> previousIncomeAmounts(final String municipalityId, final String errandId, final String applicant, final YearMonth applicationMonth) {
		try {
			return lifecareCaseService.previousCalculationIncomeAmounts(municipalityId, errandId, applicant, applicationMonth);
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the previous calculation income amounts — the income comparison is skipped ({})", e.getClass().getSimpleName());
			return Map.of();
		}
	}

	/**
	 * The previous calculation's per-member norm amounts, best-effort — a failed Lifecare read leaves the Belopp column
	 * empty.
	 */
	private Map<String, BigDecimal> previousPersonAmounts(final String municipalityId, final String errandId, final String applicant, final YearMonth applicationMonth) {
		try {
			return lifecareCaseService.previousPersonAmounts(municipalityId, errandId, applicant, applicationMonth);
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the previous calculation person amounts — the person rows get no amount ({})", e.getClass().getSimpleName());
			return Map.of();
		}
	}

	/** The previous calculation's per-cost-type approved amounts, best-effort — a failed Lifecare read degrades to none. */
	private Map<String, BigDecimal> previousExpenseAmounts(final String municipalityId, final String errandId, final String applicant, final YearMonth applicationMonth) {
		try {
			return lifecareCaseService.previousExpenseAmounts(municipalityId, errandId, applicant, applicationMonth);
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the previous calculation expense amounts — expense history treated as missing ({})", e.getClass().getSimpleName());
			return Map.of();
		}
	}

	/** The applicant's age from a Swedish personnummer (YYYYMMDD…), or {@code null} when it cannot be parsed. */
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

	/**
	 * The (editable) draft calculation for an errand — the FamilyCare income rows the caseworker reviews and may edit
	 * before a decision. Scoped: throws {@code 404} when the errand (or its draft) is missing.
	 */
	@Transactional(readOnly = true)
	public CalculationDraft getDraft(final String municipalityId, final String namespace, final String errandId) {
		errandService.readErrand(municipalityId, namespace, errandId); // scope check (404 when missing)
		return draftService.get(errandId);
	}

	/** Caseworker edit of the draft header — norm, calculation dates and custom household size (common costs). */
	public CalculationDraft patchDraftHeader(final String municipalityId, final String namespace, final String errandId, final NormHeaderInput input) {
		errandService.readErrand(municipalityId, namespace, errandId); // scope check (404 when missing)
		return draftService.patchHeader(errandId, input);
	}

	private static String requireClassifiedIncomes(final CalculationRequest request) {
		return ofNullable(request.getClassifiedIncomes()).filter(StringUtils::hasText)
			.orElseThrow(() -> Problem.valueOf(BAD_REQUEST, "classifiedIncomes is required — the SSBTEK rules is evaluated in the process, not caremanagement"));
	}

	/**
	 * Surface the calculation's income warnings on the errand as a single {@code Decision(RECOMMENDATION)} — written
	 * once (the daily loop re-runs prepare, but the recommendation is not duplicated). The value is {@code
	 * REVIEW_REQUIRED} when there is anything to review (unhandled incomes, incomes changed or new since the previous
	 * normberäkning, or still-missing SSBTEK data) and {@code OK} otherwise; the description lists the warnings in plain
	 * language. It is written on
	 * careM's SSBTEK basis whether or not the caseworker has saved the normberäkning in Lifecare yet, so it is explicitly
	 * preliminary.
	 */
	private void recordRecommendationOnce(final String municipalityId, final String namespace, final String errandId, final CalculationResponse response) {
		final var alreadyRecorded = decisionService.readAll(municipalityId, namespace, errandId).stream()
			.anyMatch(decision -> RECOMMENDATION_TYPE.equals(decision.getDecisionType()));
		if (alreadyRecorded) {
			return;
		}

		final var warnings = Stream.of(
			response.getUnhandledIncomes().stream().map("Ej överförd inkomst: "::concat),
			// The change texts name the type and say themselves whether it is new or changed.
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

	/**
	 * Reflect SSBTEK completeness in the errand status — {@code SUPPLEMENT_REQUESTED} while incomplete, {@code
	 * AWAITING_DECISION} when complete — writing only when it actually changes (the daily loop re-runs prepare, so an
	 * unchanged status is a no-op). An errand that has ended is never moved out of its terminal status, whatever the
	 * completeness. {@link #prepareCalculation} already answers for an errand that had ended when the run began; this
	 * covers the status read here, so that no path through the run can undo a withdrawal.
	 */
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

	/** Resolve a partyId to its personnummer (read for the applicant's age), or 404 when the citizen is unknown. */
	private String personalNumber(final String municipalityId, final String partyId) {
		return citizenService.getPersonalNumber(municipalityId, partyId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, "No citizen found for partyId " + partyId));
	}

	/**
	 * The application's norm types as the Swedish names FamilyCare's norm catalogue uses. The translation lives here
	 * because {@code normType} is this errand type's vocabulary: the lifecare module serves every errand type and has
	 * no business knowing what {@code NATIONAL_NORM} means, which is also what the module cycle check enforces.
	 */
	private static List<String> normNames(final List<String> normTypes) {
		return ofNullable(normTypes).orElseGet(List::of).stream()
			.map(FinancialAssistanceLabels::normTypeDisplayName)
			.filter(StringUtils::hasText)
			.toList();
	}
}
