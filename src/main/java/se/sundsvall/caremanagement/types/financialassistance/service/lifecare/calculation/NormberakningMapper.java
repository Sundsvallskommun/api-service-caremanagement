package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation;

import generated.se.sundsvall.lifecareintegrator.Calculation;
import generated.se.sundsvall.lifecareintegrator.CalculationExpense;
import generated.se.sundsvall.lifecareintegrator.NormCalculation;
import generated.se.sundsvall.lifecareintegrator.NormCalculationCatalogue;
import generated.se.sundsvall.lifecareintegrator.NormCalculationCatalogueEntry;
import generated.se.sundsvall.lifecareintegrator.NormCalculationExpense;
import generated.se.sundsvall.lifecareintegrator.NormCalculationIncome;
import generated.se.sundsvall.lifecareintegrator.NormCalculationMember;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.IntStream;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CalculationDraft;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormExpenseInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormExpenseRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormIncomeInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormIncomeRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormPersonInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormPersonRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.TypeOption;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareCalculationSummary;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareCalculationView;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningDraft;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningExpenseRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningIncomeRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningNormRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningPersonRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningPreviousCalculation;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningPreviousExpense;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningPreviousIncome;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningPreviousPerson;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningRowInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningTypeOption;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningTypes;
import se.sundsvall.dept44.problem.Problem;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

/**
 * The normberäkning's API views: careM's draft and a beräkning saved in Lifecare in the one shape the Normberäkning tab
 * reads, Lifecare's summering, the previous beräkning, and the type catalogues.
 * The views mirror Drakel's BFF responses field for field.
 */
final class NormberakningMapper {

	/** Where the caseworker picks a date: a plain date is the start of that day here, not in the container's UTC. */
	private static final ZoneId SWEDEN = ZoneId.of("Europe/Stockholm");

	static final String SOURCE_CAREM = "CAREM";
	static final String SOURCE_LIFECARE = "LIFECARE";

	/** Every row the tab edits in Lifecare is the caseworker's own. */
	private static final String CASEWORKER_ORIGIN = "CASEWORKER";
	static final String ROLE_APPLICANT = "APPLICANT";
	static final String BUCKET_EXPENSE = "EXPENSE";
	static final String BUCKET_SPECIAL_EXPENSE = "SPECIAL_EXPENSE";
	/** lifecare-integrator's member roles as careM's draft names them; another adult has none. */
	private static final Map<String, String> ROLES = Map.of("applicant", ROLE_APPLICANT, "coApplicant", "CO_APPLICANT", "visitationChild", "VISITATION_CHILD", "child", "CHILD");

	private NormberakningMapper() {}

	// ---- careM's draft ---------------------------------------------------------------------------------------------

	/**
	 * careM's draft in the tab's shape, each person carrying its personnummer.
	 *
	 * @param  draft           the draft
	 * @param  personalNumbers personnummer by partyId, best-effort
	 * @return                 the view
	 */
	static NormberakningDraft toCaremDraftView(final CalculationDraft draft, final Map<String, String> personalNumbers) {
		return NormberakningDraft.create()
			.withErrandId(draft.getErrandId())
			.withApplicationMonth(draft.getApplicationMonth())
			.withNormId(draft.getNormId())
			.withNormType(draft.getNormType())
			.withNormTypeDisplayNames(draft.getNormTypeDisplayNames())
			.withCalculationFromDate(asString(draft.getCalculationFromDate()))
			.withCalculationToDate(asString(draft.getCalculationToDate()))
			.withCalculationDate(asString(draft.getCalculationDate()))
			.withHasCustomHouseholdSize(draft.getHasCustomHouseholdSize())
			.withHouseholdSize(draft.getHouseholdSize())
			.withPersons(list(draft.getPersons(), person -> toCaremPersonRow(person, personalNumbers)))
			.withIncomes(list(draft.getIncomes(), NormberakningMapper::toCaremIncomeRow))
			.withExpenses(list(draft.getExpenses(), NormberakningMapper::toCaremExpenseRow))
			.withSpecialExpenses(list(draft.getSpecialExpenses(), NormberakningMapper::toCaremExpenseRow))
			.withIncomeSum(draft.getIncomeSum())
			.withExpenseSum(draft.getExpenseSum())
			.withSpecialExpenseSum(draft.getSpecialExpenseSum())
			.withCreated(asString(draft.getCreated()))
			.withUpdated(asString(draft.getUpdated()))
			.withSource(SOURCE_CAREM);
	}

	private static NormberakningPersonRow toCaremPersonRow(final NormPersonRow row, final Map<String, String> personalNumbers) {
		return NormberakningPersonRow.create()
			.withId(row.getId())
			.withPosition(row.getPosition())
			.withOrigin(row.getOrigin())
			.withPartyId(row.getPartyId())
			.withPersonalNumber(Optional.ofNullable(row.getPartyId()).map(personalNumbers::get).orElse(null))
			.withRole(row.getRole())
			.withRoleDisplayName(row.getRoleDisplayName())
			.withName(row.getName())
			.withProcessDays(row.getProcessDays())
			.withCaseworkerDays(row.getCaseworkerDays())
			.withEffectiveDays(row.getEffectiveDays())
			.withIncluded(row.isIncluded())
			.withDeviationFromDate(asString(row.getDeviationFromDate()))
			.withDeviationToDate(asString(row.getDeviationToDate()))
			.withNormInterval(row.getNormInterval())
			.withAmount(row.getAmount())
			.withDeleted(row.isDeleted())
			.withNote(row.getNote());
	}

	private static NormberakningIncomeRow toCaremIncomeRow(final NormIncomeRow row) {
		return NormberakningIncomeRow.create()
			.withId(row.getId())
			.withPosition(row.getPosition())
			.withOrigin(row.getOrigin())
			.withTypeId(row.getTypeId())
			.withTypeName(row.getTypeName())
			.withApplicantProcessAmount(row.getApplicantProcessAmount())
			.withApplicantCaseworkerAmount(row.getApplicantCaseworkerAmount())
			.withApplicantEffectiveAmount(row.getApplicantEffectiveAmount())
			.withApplicantAmountDate(asString(row.getApplicantAmountDate()))
			.withCoapplicantProcessAmount(row.getCoapplicantProcessAmount())
			.withCoapplicantCaseworkerAmount(row.getCoapplicantCaseworkerAmount())
			.withCoapplicantEffectiveAmount(row.getCoapplicantEffectiveAmount())
			.withCoapplicantAmountDate(asString(row.getCoapplicantAmountDate()))
			.withDeleted(row.isDeleted())
			.withNote(row.getNote());
	}

	private static NormberakningExpenseRow toCaremExpenseRow(final NormExpenseRow row) {
		return NormberakningExpenseRow.create()
			.withId(row.getId())
			.withPosition(row.getPosition())
			.withOrigin(row.getOrigin())
			.withBucket(row.getBucket())
			.withCostType(row.getCostType())
			.withCostTypeDisplayName(row.getCostTypeDisplayName())
			.withOtherSubType(row.getOtherSubType())
			.withSpecification(row.getSpecification())
			.withAppliedAmount(row.getAppliedAmount())
			.withProcessAmount(row.getProcessAmount())
			.withCaseworkerAmount(row.getCaseworkerAmount())
			.withEffectiveAmount(row.getEffectiveAmount())
			.withDeleted(row.isDeleted())
			.withNote(row.getNote());
	}

	// ---- the beräkning in Lifecare ---------------------------------------------------------------------------------

	/**
	 * The saved beräkning in the tab's draft shape, marked as Lifecare's.
	 *
	 * @param  calculation      the beräkning as lifecare-integrator answers it
	 * @param  applicationMonth the errand's application month, yyyy-MM
	 * @param  personalNumbers  personnummer by partyId, best-effort
	 * @return                  the view
	 */
	static NormberakningDraft toLifecareDraftView(final NormCalculation calculation, final String applicationMonth, final Map<String, String> personalNumbers) {
		final var members = list(calculation.getMembers(), member -> member);
		final var incomes = list(calculation.getIncomes(), income -> income);
		final var normTypeDisplayNames = new ArrayList<String>();
		Optional.ofNullable(calculation.getNormName()).filter(name -> !name.isEmpty()).ifPresent(normTypeDisplayNames::add);
		final var normRows = Optional.ofNullable(calculation.getCatalogue()).map(NormCalculationCatalogue::getNormRows).orElse(null);

		return NormberakningDraft.create()
			.withApplicationMonth(applicationMonth)
			.withNormId(calculation.getNormId())
			.withNormTypeDisplayNames(normTypeDisplayNames)
			.withCalculationFromDate(asString(calculation.getStartDate()))
			.withCalculationToDate(asString(calculation.getEndDate()))
			.withCalculationDate(asString(calculation.getDate()))
			.withHasCustomHouseholdSize(Boolean.TRUE.equals(calculation.getCustomHouseholdSize()))
			.withHouseholdSize(calculation.getHouseholdSize())
			.withPersons(IntStream.range(0, members.size()).mapToObj(index -> toLifecarePersonRow(members.get(index), index, personalNumbers)).toList())
			.withApplicantJobStimulus(Boolean.TRUE.equals(calculation.getApplicantJobStimulus()))
			.withCoapplicantJobStimulus(Boolean.TRUE.equals(calculation.getCoApplicantJobStimulus()))
			.withIncomes(IntStream.range(0, incomes.size()).mapToObj(index -> toLifecareIncomeRow(incomes.get(index), index)).toList())
			.withExpenses(toLifecareExpenseRows(calculation.getExpenses(), BUCKET_EXPENSE))
			.withSpecialExpenses(toLifecareExpenseRows(calculation.getSpecialExpenses(), BUCKET_SPECIAL_EXPENSE))
			.withNormRows(list(normRows, row -> NormberakningNormRow.create().withId(row.getId()).withName(row.getName())))
			.withAmountForHouseholdSize(calculation.getAmountForHouseholdSize())
			.withCommonHouseholdCost(calculation.getCommonHouseholdCost())
			.withFamilyMembers((int) members.stream().filter(member -> Boolean.TRUE.equals(member.getIncluded())).count())
			.withIncomeSum(calculation.getIncomeSum())
			.withExpenseSum(calculation.getExpenseSum())
			.withSpecialExpenseSum(calculation.getSpecialExpenseSum())
			.withUpdated(calculation.getUpdated())
			.withSource(SOURCE_LIFECARE)
			.withFinalized(Boolean.TRUE.equals(calculation.getFinalized()));
	}

	private static NormberakningPersonRow toLifecarePersonRow(final NormCalculationMember member, final int index, final Map<String, String> personalNumbers) {
		return NormberakningPersonRow.create()
			.withId(member.getRowId())
			.withRole(Optional.ofNullable(member.getRole()).map(ROLES::get).orElse(null))
			.withPosition(index)
			.withOrigin(CASEWORKER_ORIGIN)
			.withPartyId(member.getPartyId())
			.withPersonalNumber(Optional.ofNullable(member.getPartyId()).map(personalNumbers::get).orElse(null))
			.withName(member.getName())
			.withIncluded(Boolean.TRUE.equals(member.getIncluded()))
			.withAmount(member.getAmount())
			.withDeviationFromDate(asString(member.getDeviationFromDate()))
			.withDeviationToDate(asString(member.getDeviationToDate()))
			.withEffectiveDays(member.getDays())
			.withCaseworkerDays(member.getDays())
			.withNormRowId(member.getNormRowId())
			.withNormInterval(member.getNormRowName());
	}

	/**
	 * An income as the tab shows it. When jobbstimulans is counted on a side, the amount entered is the gross and
	 * Lifecare's counted amount is shown beside it.
	 */
	private static NormberakningIncomeRow toLifecareIncomeRow(final NormCalculationIncome income, final int index) {
		final var view = NormberakningIncomeRow.create()
			.withId(income.getRowId())
			.withPosition(index)
			.withOrigin(CASEWORKER_ORIGIN)
			.withTypeId(income.getTypeId())
			.withTypeName(income.getTypeName())
			.withApplicantCaseworkerAmount(income.getAmountApplicant())
			.withApplicantEffectiveAmount(income.getAmountApplicant())
			.withApplicantAmountDate(asString(income.getApplicantDate()))
			.withCoapplicantCaseworkerAmount(income.getAmountCoApplicant())
			.withCoapplicantEffectiveAmount(income.getAmountCoApplicant())
			.withCoapplicantAmountDate(asString(income.getCoApplicantDate()))
			.withNote(income.getNote());
		if (Boolean.TRUE.equals(income.getApplicantJobStimulus())) {
			view.withApplicantJobStimulus(true).withApplicantCountedAmount(income.getCountedApplicant());
		}
		if (Boolean.TRUE.equals(income.getCoApplicantJobStimulus())) {
			view.withCoapplicantJobStimulus(true).withCoapplicantCountedAmount(income.getCountedCoApplicant());
		}
		return view;
	}

	private static List<NormberakningExpenseRow> toLifecareExpenseRows(final List<NormCalculationExpense> expenses, final String bucket) {
		final var rows = list(expenses, expense -> expense);
		return IntStream.range(0, rows.size()).mapToObj(position -> {
			final var row = rows.get(position);
			return NormberakningExpenseRow.create()
				.withId(row.getRowId())
				.withPosition(position)
				.withOrigin(CASEWORKER_ORIGIN)
				.withBucket(bucket)
				.withCostType(asString(row.getTypeId()))
				.withCostTypeDisplayName(row.getTypeName())
				.withAppliedAmount(row.getAppliedAmount())
				.withCaseworkerAmount(row.getApprovedAmount())
				.withEffectiveAmount(row.getApprovedAmount())
				.withNote(row.getNote());
		}).toList();
	}

	/**
	 * The saved beräkning with Lifecare's summering, without the household.
	 *
	 * @param  calculation the beräkning as lifecare-integrator answers it
	 * @return             the view
	 */
	static LifecareCalculationView toLifecareCalculationView(final NormCalculation calculation) {
		final var summary = Optional.ofNullable(calculation.getSummary())
			.map(lifecare -> LifecareCalculationSummary.create()
				.withIncome(lifecare.getIncome())
				.withJobStimulus(lifecare.getJobStimulus())
				.withJobStimulusDeduction(lifecare.getJobStimulusDeduction())
				.withNorm(lifecare.getNorm())
				.withFamilyCost(lifecare.getFamilyCost())
				.withCommonHouseholdCost(lifecare.getCommonHouseholdCost())
				.withExpenses(lifecare.getExpenses())
				.withSum(lifecare.getSum())
				.withSpecialExpenses(lifecare.getSpecialExpenses())
				.withResult(lifecare.getResult()))
			.orElse(null);
		return LifecareCalculationView.create()
			.withId(calculation.getCalculationId())
			.withNormName(calculation.getNormName())
			.withDate(asString(calculation.getDate()))
			.withStartDate(asString(calculation.getStartDate()))
			.withEndDate(asString(calculation.getEndDate()))
			.withFinalized(Boolean.TRUE.equals(calculation.getFinalized()))
			.withUpdated(calculation.getUpdated())
			.withSummary(summary);
	}

	/**
	 * The previous beräkning as the tab shows it. The sums are Lifecare's own and positive; only the balance keeps its
	 * sign.
	 *
	 * @param  calculation the previous beräkning as lifecare-integrator answers it
	 * @return             the view
	 */
	static NormberakningPreviousCalculation toPreviousCalculation(final Calculation calculation) {
		return NormberakningPreviousCalculation.create()
			.withId(calculation.getId())
			.withNorm(calculation.getNorm())
			.withFromDate(asString(calculation.getFromDate()))
			.withToDate(asString(calculation.getToDate()))
			.withIncomeSum(calculation.getIncomeSum())
			.withExpenseSum(calculation.getExpenseSum())
			.withSpecialExpenseSum(calculation.getSpecialExpenseSum())
			.withNormSum(calculation.getNormSum())
			.withCommonHouseholdCost(calculation.getCommonHouseholdCost())
			.withFamilyCost(calculation.getFamilyCost())
			.withBalance(calculation.getBalance())
			.withTotalSum(calculation.getTotalSum())
			.withIsFinal(Boolean.TRUE.equals(calculation.getFinalCalculation()))
			.withPersons(list(calculation.getPersons(), person -> NormberakningPreviousPerson.create()
				.withName(person.getName())
				.withAmount(person.getAmount())
				.withDeviationFromDate(asString(person.getDeviationFromDate()))
				.withDeviationToDate(asString(person.getDeviationToDate()))))
			.withIncomes(list(calculation.getIncomes(), income -> NormberakningPreviousIncome.create()
				.withType(income.getType())
				.withAmountApplicant(income.getAmountApplicant())
				.withApplicantSearchDate(asString(income.getApplicantSearchDate()))
				.withAmountCoApplicant(income.getAmountCoApplicant())
				.withCoApplicantSearchDate(asString(income.getCoApplicantSearchDate()))))
			.withExpenses(list(calculation.getExpenses(), NormberakningMapper::toPreviousExpense))
			.withSpecialExpenses(list(calculation.getSpecialExpenses(), NormberakningMapper::toPreviousExpense));
	}

	private static NormberakningPreviousExpense toPreviousExpense(final CalculationExpense expense) {
		return NormberakningPreviousExpense.create()
			.withType(expense.getType())
			.withAppliedAmount(expense.getAppliedAmount())
			.withApprovedAmount(expense.getApprovedAmount());
	}

	// ---- catalogues ------------------------------------------------------------------------------------------------

	/** Lifecare's catalogue entries as options: the code is the Lifecare id. */
	static List<NormberakningTypeOption> toTypeOptions(final List<NormCalculationCatalogueEntry> entries) {
		return list(entries, entry -> NormberakningTypeOption.create().withCode(asString(entry.getId())).withDisplayName(entry.getName()));
	}

	/**
	 * Lifecare's norms, income, utgift and levnadskostnad types as the tab offers them.
	 *
	 * @param  catalogue the catalogue as lifecare-integrator answers it
	 * @return           the catalogues
	 */
	static NormberakningTypes toTypes(final NormCalculationCatalogue catalogue) {
		return NormberakningTypes.create()
			.withNorms(toTypeOptions(catalogue.getNorms()))
			.withIncomeTypes(toTypeOptions(catalogue.getIncomeTypes()))
			.withCostTypes(toTypeOptions(catalogue.getExpenseTypes()))
			.withLivingCostTypes(toTypeOptions(catalogue.getSpecialExpenseTypes()));
	}

	/** careM's type as an option, preferring the Lifecare label over the citizen one. */
	static NormberakningTypeOption toTypeOption(final TypeOption type) {
		return NormberakningTypeOption.create()
			.withCode(type.getCode())
			.withDisplayName(Optional.ofNullable(type.getInternalDisplayName())
				.or(() -> Optional.ofNullable(type.getExternalDisplayName()))
				.orElse(type.getCode()));
	}

	// ---- row input to careM's draft --------------------------------------------------------------------------------

	/** The income fields of a row input, for careM's draft. */
	static NormIncomeInput toIncomeInput(final NormberakningRowInput input) {
		return NormIncomeInput.create()
			.withTypeId(input.getTypeId())
			.withTypeName(input.getTypeName())
			.withApplicantCaseworkerAmount(input.getApplicantCaseworkerAmount())
			.withApplicantAmountDate(toDateTime(input.getApplicantAmountDate()))
			.withCoapplicantCaseworkerAmount(input.getCoapplicantCaseworkerAmount())
			.withCoapplicantAmountDate(toDateTime(input.getCoapplicantAmountDate()))
			.withNote(input.getNote());
	}

	/** The expense fields of a row input, for careM's draft. */
	static NormExpenseInput toExpenseInput(final NormberakningRowInput input) {
		return NormExpenseInput.create()
			.withCostType(input.getCostType())
			.withBucket(input.getBucket())
			.withOtherSubType(input.getOtherSubType())
			.withSpecification(input.getSpecification())
			.withAppliedAmount(input.getAppliedAmount())
			.withCaseworkerAmount(input.getCaseworkerAmount())
			.withNote(input.getNote());
	}

	/** The person fields of a row input, for careM's draft. */
	static NormPersonInput toPersonInput(final NormberakningRowInput input) {
		return NormPersonInput.create()
			.withPartyId(input.getPartyId())
			.withRole(input.getRole())
			.withName(input.getName())
			.withCaseworkerDays(input.getCaseworkerDays())
			.withIncluded(input.getIncluded())
			.withDeviationFromDate(toDate(input.getDeviationFromDate()))
			.withDeviationToDate(toDate(input.getDeviationToDate()))
			.withNormInterval(input.getNormInterval())
			.withNote(input.getNote());
	}

	/**
	 * The attribution date as the draft stores it. The API takes an ISO date or date-time, as the Lifecare path does; a
	 * plain date is the start of that day in Sweden, where the caseworker picked it.
	 */
	private static OffsetDateTime toDateTime(final String value) {
		if (value == null) {
			return null;
		}
		try {
			return OffsetDateTime.parse(value);
		} catch (final DateTimeParseException _) {
			try {
				return LocalDate.parse(value).atStartOfDay(SWEDEN).toOffsetDateTime();
			} catch (final DateTimeParseException _) {
				throw Problem.valueOf(BAD_REQUEST, "'%s' is not an ISO date or date-time with offset".formatted(value));
			}
		}
	}

	private static LocalDate toDate(final String value) {
		try {
			return Optional.ofNullable(value).map(LocalDate::parse).orElse(null);
		} catch (final DateTimeParseException _) {
			throw Problem.valueOf(BAD_REQUEST, "'%s' is not an ISO date".formatted(value));
		}
	}

	// ---- helpers ---------------------------------------------------------------------------------------------------

	private static String asString(final Object value) {
		if (value instanceof final OffsetDateTime dateTime) {
			return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(dateTime);
		}
		return Optional.ofNullable(value).map(Objects::toString).orElse(null);
	}

	private static <T, R> List<R> list(final List<T> source, final Function<T, R> mapper) {
		return Optional.ofNullable(source).orElse(List.of()).stream().map(mapper).toList();
	}
}
