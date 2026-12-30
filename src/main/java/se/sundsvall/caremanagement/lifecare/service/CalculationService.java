package se.sundsvall.caremanagement.lifecare.service;

import generated.se.sundsvall.lifecareintegrator.CalculationExpenseRequest;
import generated.se.sundsvall.lifecareintegrator.CalculationIncomeRequest;
import generated.se.sundsvall.lifecareintegrator.CalculationPersonRequest;
import generated.se.sundsvall.lifecareintegrator.CalculationProposal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.lifecare.service.mapper.ApplicationIncomeToFamilyCareMapper;
import se.sundsvall.caremanagement.lifecare.service.mapper.CalculationAssembler;
import se.sundsvall.caremanagement.lifecare.service.mapper.ClassifiedIncomeToFamilyCareMapper;
import se.sundsvall.caremanagement.lifecare.service.mapper.ExpenseTypeMapper;
import se.sundsvall.caremanagement.lifecare.service.mapper.MapperUtil;
import se.sundsvall.caremanagement.lifecare.service.model.ApplicationIncome;
import se.sundsvall.caremanagement.lifecare.service.model.ApplicationIncomeLines;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationHeader;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationSections;
import se.sundsvall.caremanagement.lifecare.service.model.ClassifiedIncome;
import se.sundsvall.caremanagement.lifecare.service.model.Completeness;
import se.sundsvall.caremanagement.lifecare.service.model.EffectiveExpense;
import se.sundsvall.caremanagement.lifecare.service.model.EffectiveIncome;
import se.sundsvall.caremanagement.lifecare.service.model.EffectivePerson;
import se.sundsvall.caremanagement.lifecare.service.model.FamilyCareIncomeLine;
import se.sundsvall.caremanagement.lifecare.service.model.IncomeTypeTotal;
import se.sundsvall.dept44.problem.Problem;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import static java.time.temporal.ChronoUnit.DAYS;
import static java.util.Optional.ofNullable;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static se.sundsvall.caremanagement.lifecare.service.mapper.ExpenseTypeMapper.BUCKET_SPECIAL_EXPENSE;

@Service
public class CalculationService {

	private static final Logger LOG = LoggerFactory.getLogger(CalculationService.class);
	private static final ZoneId SWEDEN = ZoneId.of("Europe/Stockholm");
	static final int FULL_MONTH_DAYS = 30;
	private static final String UNKNOWN_INCOME_TYPE = "Income row '%s' has no Lifecare income type id and its name matches none of Lifecare's income types";

	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;
	private final LifecareCaseService lifecareCaseService;
	private final ObjectMapper objectMapper;

	public CalculationService(final LifecareIntegratorIntegration lifecareIntegratorIntegration, final LifecareCaseService lifecareCaseService,
		final ObjectMapper objectMapper) {
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
		this.lifecareCaseService = lifecareCaseService;
		this.objectMapper = objectMapper;
	}

	public List<ClassifiedIncome> classifiedIncomes(final String classifiedIncomesJson) {
		return parse(classifiedIncomesJson);
	}

	public List<FamilyCareIncomeLine> incomeLines(final String municipalityId, final String errandId, final String applicantPartyId, final YearMonth applicationMonth, final String classifiedIncomesJson,
		final Map<String, String> childNames) {
		final var proposal = lifecareIntegratorIntegration.getCalculationProposal(municipalityId, errandId, applicantPartyId);
		final var transferable = ClassifiedIncomeToFamilyCareMapper.withoutAlreadyTransferred(
			parse(classifiedIncomesJson), previousIncomeTypes(municipalityId, errandId, applicantPartyId, applicationMonth));
		return ClassifiedIncomeToFamilyCareMapper.toIncomeLines(transferable, proposal, childNames);
	}

	public ApplicationIncomeLines applicationIncomeLines(final String municipalityId, final String errandId, final String applicantPartyId, final List<ApplicationIncome> incomes) {
		final var proposal = lifecareIntegratorIntegration.getCalculationProposal(municipalityId, errandId, applicantPartyId);
		return ApplicationIncomeToFamilyCareMapper.toIncomeLines(incomes, proposal);
	}

	public List<IncomeTypeTotal> incomeTypeTotals(final String municipalityId, final String errandId, final String applicantPartyId, final YearMonth applicationMonth,
		final String classifiedIncomesJson) {
		final var proposal = lifecareIntegratorIntegration.getCalculationProposal(municipalityId, errandId, applicantPartyId);
		final var transferable = ClassifiedIncomeToFamilyCareMapper.withoutAlreadyTransferred(
			parse(classifiedIncomesJson), previousIncomeTypes(municipalityId, errandId, applicantPartyId, applicationMonth));
		return ClassifiedIncomeToFamilyCareMapper.toIncomeTypeTotals(transferable, proposal);
	}

	public List<ClassifiedIncome> untransferableIncomes(final String municipalityId, final String errandId, final String applicantPartyId, final YearMonth applicationMonth,
		final String classifiedIncomesJson) {
		final var proposal = lifecareIntegratorIntegration.getCalculationProposal(municipalityId, errandId, applicantPartyId);
		final var transferable = ClassifiedIncomeToFamilyCareMapper.withoutAlreadyTransferred(
			parse(classifiedIncomesJson), previousIncomeTypes(municipalityId, errandId, applicantPartyId, applicationMonth));
		return ClassifiedIncomeToFamilyCareMapper.untransferable(transferable, proposal);
	}

	// Reuses the incomeLines filter so the two cannot disagree about what was transferred.
	public List<ClassifiedIncome> lateTransferredComparisonIncomes(final String municipalityId, final String errandId, final String applicantPartyId,
		final YearMonth applicationMonth, final String classifiedIncomesJson) {
		return ClassifiedIncomeToFamilyCareMapper.withoutAlreadyTransferred(
			parse(classifiedIncomesJson), previousIncomeTypes(municipalityId, errandId, applicantPartyId, applicationMonth)).stream()
			.filter(ClassifiedIncome::isFromComparisonPeriod)
			.toList();
	}

	// Best-effort: a failed read filters nothing. A double-counted income shows as a duplicate warning; a withheld one
	// would show nothing at all.
	private List<String> previousIncomeTypes(final String municipalityId, final String errandId, final String applicantPartyId, final YearMonth applicationMonth) {
		try {
			return lifecareCaseService.previousCalculationIncomeTypes(municipalityId, errandId, applicantPartyId, applicationMonth);
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the previous month's calculation — transferring the comparison period unfiltered ({})", e.getClass().getSimpleName());
			return List.of();
		}
	}

	public Completeness completeness(final String municipalityId, final String errandId, final String applicantPartyId, final YearMonth applicationMonth, final String classifiedIncomesJson) {
		final var proposal = lifecareIntegratorIntegration.getCalculationProposal(municipalityId, errandId, applicantPartyId);
		final var missing = missingPreviousIncomeTypes(municipalityId, errandId, applicantPartyId, applicationMonth, parse(classifiedIncomesJson), proposal);
		return new Completeness(missing.isEmpty(), missing);
	}

	public record NormChoice(Integer normId, boolean preferredMatched) {}

	public NormChoice selectNormId(final String municipalityId, final String errandId, final String applicantPartyId, final YearMonth applicationMonth,
		final List<String> preferredNames, final List<String> fallbackNames) {
		final var proposal = lifecareIntegratorIntegration.getCalculationProposal(municipalityId, errandId, applicantPartyId);
		return CalculationAssembler.matchingNormId(proposal, applicationMonth, preferredNames)
			.map(normId -> new NormChoice(normId, true))
			.orElseGet(() -> new NormChoice(CalculationAssembler.selectNormId(proposal, applicationMonth, fallbackNames).orElse(null), false));
	}

	public Integer commitEffective(final String municipalityId, final String errandId, final String applicantPartyId, final YearMonth applicationMonth, final CalculationHeader header,
		final List<EffectiveIncome> incomes, final List<EffectiveExpense> expenses, final List<EffectivePerson> persons) {

		final var proposal = lifecareIntegratorIntegration.getCalculationProposal(municipalityId, errandId, applicantPartyId);
		final var incomeTypeIds = MapperUtil.indexIncomeTypeIds(proposal);
		final var incomeDtos = ofNullable(incomes).orElseGet(List::of).stream().map(income -> toIncomeDto(income, incomeTypeIds)).toList();

		final var allExpenses = ofNullable(expenses).orElseGet(List::of);
		final var expenseDtos = allExpenses.stream()
			.filter(expense -> !BUCKET_SPECIAL_EXPENSE.equals(expense.bucket()))
			.map(expense -> toExpenseDto(expense, proposal)).filter(Objects::nonNull).toList();
		final var specialExpenseDtos = allExpenses.stream()
			.filter(expense -> BUCKET_SPECIAL_EXPENSE.equals(expense.bucket()))
			.map(expense -> toExpenseDto(expense, proposal)).filter(Objects::nonNull).toList();

		final var periodDays = familyCarePeriodDays(header, applicationMonth);
		final var personDtos = ofNullable(persons).orElseGet(List::of).stream().map(person -> toPersonDto(person, periodDays)).toList();

		final var sections = new CalculationSections(incomeDtos, expenseDtos, specialExpenseDtos, personDtos, header);
		// No norm names: the header carries the norm chosen by selectNormId, which overrides the assembler's pick.
		final var body = CalculationAssembler.assemble(applicantPartyId, proposal, sections, applicationMonth, List.of());
		return lifecareIntegratorIntegration.createCalculation(municipalityId, errandId, body);
	}

	private static CalculationIncomeRequest toIncomeDto(final EffectiveIncome income, final Map<String, Integer> incomeTypeIds) {
		return new CalculationIncomeRequest()
			.typeId(incomeTypeId(income, incomeTypeIds))
			.applicantAmount(income.applicantAmount())
			.applicantAmountDate(toDate(income.applicantAmountDate()))
			.coApplicantAmount(income.coApplicantAmount())
			.coApplicantAmountDate(toDate(income.coApplicantAmountDate()))
			.note(MapperUtil.toLifecareNote(income.note()));
	}

	// Refused rather than skipped like an unknown expense: leaving an income out changes the amount granted.
	private static Integer incomeTypeId(final EffectiveIncome income, final Map<String, Integer> incomeTypeIds) {
		return ofNullable(income.typeId())
			.or(() -> ofNullable(incomeTypeIds.get(MapperUtil.normalize(income.typeName()))))
			.orElseThrow(() -> Problem.valueOf(BAD_REQUEST, UNKNOWN_INCOME_TYPE.formatted(income.typeName())));
	}

	private static CalculationExpenseRequest toExpenseDto(final EffectiveExpense expense, final CalculationProposal proposal) {
		return ExpenseTypeMapper.resolveExpenseTypeId(expense.costType(), proposal, expense.bucket())
			.map(id -> new CalculationExpenseRequest().typeId(id).amount(expense.appliedAmount()).approvedAmount(expense.approvedAmount()).note(MapperUtil.toLifecareNote(expense.note())))
			.orElse(null);
	}

	private static CalculationPersonRequest toPersonDto(final EffectivePerson person, final long periodDays) {
		return new CalculationPersonRequest()
			.partyId(person.partyId())
			.numberOfDays(cappedDays(person.numberOfDays(), periodDays))
			.deviationFromDate(person.deviationFromDate())
			.deviationToDate(person.deviationToDate());
	}

	// FamilyCare refuses a NumberOfDays above the days between the period's first and last day (29 for September), not
	// the inclusive count. Observed against the live API, the spec says nothing, so it is used only as a cap.
	private static long familyCarePeriodDays(final CalculationHeader header, final YearMonth applicationMonth) {
		final var from = ofNullable(header).map(CalculationHeader::calculationFromDate).orElseGet(() -> applicationMonth.atDay(1));
		final var to = ofNullable(header).map(CalculationHeader::calculationToDate).orElseGet(applicationMonth::atEndOfMonth);
		return DAYS.between(ofNullable(from).orElseGet(() -> applicationMonth.atDay(1)), ofNullable(to).orElseGet(applicationMonth::atEndOfMonth));
	}

	// FamilyCare prorates the norm by any day count, so a full month is sent without days, as Lifecare's web app does.
	private static Integer cappedDays(final Integer days, final long periodDays) {
		if (days == null || days >= FULL_MONTH_DAYS) {
			return null;
		}
		return (int) Math.min(days.longValue(), periodDays);
	}

	// The dates are stored normalised to the JVM's zone, so the day is taken in Swedish time whatever zone that is.
	private static LocalDate toDate(final OffsetDateTime timestamp) {
		return ofNullable(timestamp).map(value -> value.atZoneSameInstant(SWEDEN).toLocalDate()).orElse(null);
	}

	// Best-effort: a failed read counts as complete, so the financial assistance process is not left waiting on it.
	private List<String> missingPreviousIncomeTypes(final String municipalityId, final String errandId, final String applicantPartyId, final YearMonth applicationMonth,
		final List<ClassifiedIncome> classified, final CalculationProposal proposal) {
		try {
			final var previousTypes = lifecareCaseService.previousCalculationIncomeTypes(municipalityId, errandId, applicantPartyId, applicationMonth);
			return ClassifiedIncomeToFamilyCareMapper.missingPreviousIncomeTypes(previousTypes, classified, proposal);
		} catch (final RuntimeException e) {
			LOG.warn("Could not determine calculation completeness against the previous month — treating as complete ({})", e.getClass().getSimpleName());
			return List.of();
		}
	}

	private List<ClassifiedIncome> parse(final String classifiedIncomesJson) {
		try {
			return List.of(objectMapper.readValue(classifiedIncomesJson, ClassifiedIncome[].class));
		} catch (final JacksonException e) {
			throw Problem.valueOf(BAD_REQUEST, "Invalid classifiedIncomes JSON");
		}
	}
}
