package se.sundsvall.caremanagement.lifecare.service;

import generated.se.sundsvall.lifecareintegrator.Actualisation;
import generated.se.sundsvall.lifecareintegrator.Calculation;
import generated.se.sundsvall.lifecareintegrator.CalculationExpense;
import generated.se.sundsvall.lifecareintegrator.CalculationIncome;
import generated.se.sundsvall.lifecareintegrator.CalculationPerson;
import generated.se.sundsvall.lifecareintegrator.Decision;
import generated.se.sundsvall.lifecareintegrator.FamilyCareDecisionDetails;
import generated.se.sundsvall.lifecareintegrator.RelatedPerson;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.lifecare.service.mapper.ExpenseTypeMapper;
import se.sundsvall.caremanagement.lifecare.service.mapper.IncomeTypeMapper;
import se.sundsvall.caremanagement.lifecare.service.mapper.MapperUtil;
import se.sundsvall.caremanagement.lifecare.service.model.PreviousFamily;
import se.sundsvall.caremanagement.lifecare.service.model.PreviousHousehold;

import static java.lang.Boolean.TRUE;
import static java.util.Comparator.comparing;
import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.toSet;
import static org.springframework.util.StringUtils.hasText;

@Service
public class LifecareCaseService {

	// Guards against a malformed decision period (e.g. 2000 to 2030) producing an unbounded month set.
	private static final int MAX_MONTHS_PER_DECISION = 36;

	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;
	private final int lookbackMonths;
	private final Set<String> openActualisationStatuses;

	LifecareCaseService(final LifecareIntegratorIntegration lifecareIntegratorIntegration,
		@Value("${lifecare.case.lookback-months:13}") final int lookbackMonths,
		@Value("${lifecare.case.open-actualisation-statuses:Aktuell}") final List<String> openActualisationStatuses) {
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
		this.lookbackMonths = lookbackMonths;
		this.openActualisationStatuses = openActualisationStatuses.stream()
			.filter(StringUtils::hasText)
			.map(LifecareCaseService::normalize)
			.collect(toSet());
	}

	public LifecareCaseSummary summarize(final String municipalityId, final String errandId, final String partyId, final LocalDate referenceDate) {
		final var start = referenceDate.minusMonths(lookbackMonths);

		final var actualisations = lifecareIntegratorIntegration.getActualisations(municipalityId, errandId, partyId, start, referenceDate);

		final var decisions = lifecareIntegratorIntegration.getDecisions(municipalityId, errandId, partyId, start, referenceDate);

		final var calculations = lifecareIntegratorIntegration.getCalculations(municipalityId, errandId, partyId, start, referenceDate);

		final var hasFootprint = !actualisations.isEmpty() || !decisions.isEmpty() || !calculations.isEmpty();

		final var decisionMonths = new TreeSet<YearMonth>();
		decisions.forEach(decision -> decisionMonths.addAll(monthsCovered(decision)));

		final var latestDecision = latestDecision(decisions);

		return new LifecareCaseSummary(
			hasFootprint,
			hasOpenCase(actualisations),
			Set.copyOf(decisionMonths),
			latestDecision.map(LifecareCaseService::periodOf).orElse(null),
			!calculations.isEmpty(),
			latestDecision.map(LifecareCaseService::hasCoApplicant).orElse(false));
	}

	// Tri-state on purpose: null means no actualisation had a readable status, which must not read as a closed case.
	@SuppressWarnings("java:S2447")
	private Boolean hasOpenCase(final List<Actualisation> actualisations) {
		final var statuses = actualisations.stream()
			.map(Actualisation::getStatus)
			.filter(StringUtils::hasText)
			.map(LifecareCaseService::normalize)
			.toList();

		if (statuses.isEmpty()) {
			return null;
		}
		return statuses.stream().anyMatch(openActualisationStatuses::contains);
	}

	private static String normalize(final String status) {
		return status.trim().toLowerCase(Locale.ROOT);
	}

	public boolean hasProtectedIdentity(final String municipalityId, final String errandId, final String partyId) {
		// Lifecare cannot flag a person it holds no record of (a first-time applicant); the population register
		// decides for them.
		return lifecareIntegratorIntegration.getPerson(municipalityId, errandId, partyId)
			.map(person -> TRUE.equals(person.getAddressProtection()) || TRUE.equals(person.getProtectedRegistration()))
			.orElse(false);
	}

	public LifecareRoster latestRoster(final String municipalityId, final String errandId, final String partyId, final LocalDate referenceDate) {
		final var start = referenceDate.minusMonths(lookbackMonths);

		final var calculations = lifecareIntegratorIntegration.getCalculations(municipalityId, errandId, partyId, start, referenceDate);

		final var decisions = lifecareIntegratorIntegration.getDecisions(municipalityId, errandId, partyId, start, referenceDate);

		final var members = latestCalculation(calculations)
			.map(Calculation::getPersons)
			.orElseGet(List::of).stream()
			.map(person -> new LifecareRoster.Member(person.getPartyId(), person.getName()))
			.toList();

		final var latestDecision = latestDecision(decisions);
		final var coApplicant = latestDecision
			.flatMap(LifecareCaseService::flaggedCoApplicant)
			.or(() -> latestDecision.flatMap(LifecareCaseService::namedCoApplicant))
			.orElse(null);

		return new LifecareRoster(partyId, coApplicant, members);
	}

	public List<String> previousCalculationIncomeTypes(final String municipalityId, final String errandId, final String partyId, final YearMonth applicationMonth) {
		return latestCalculationBefore(municipalityId, errandId, partyId, applicationMonth)
			.map(Calculation::getIncomes)
			.orElseGet(List::of).stream()
			.map(CalculationIncome::getType)
			.filter(StringUtils::hasText)
			.distinct()
			.toList();
	}

	public Map<String, BigDecimal> previousCalculationIncomeAmounts(final String municipalityId, final String errandId, final String partyId, final YearMonth applicationMonth) {
		final var amounts = new HashMap<String, BigDecimal>();
		latestCalculationBefore(municipalityId, errandId, partyId, applicationMonth)
			.map(Calculation::getIncomes)
			.orElseGet(List::of)
			.forEach(income -> IncomeTypeMapper.incomeTypeForFamilyCareName(income.getType())
				.ifPresent(incomeType -> amounts.merge(incomeType, incomeAmount(income), BigDecimal::add)));
		return amounts;
	}

	public Optional<Map<String, BigDecimal>> previousCalculationIncomeTypeAmounts(final String municipalityId, final String errandId, final String partyId, final YearMonth applicationMonth) {
		return latestCalculationBefore(municipalityId, errandId, partyId, applicationMonth)
			.map(calculation -> {
				final var amounts = new HashMap<String, BigDecimal>();
				ofNullable(calculation.getIncomes()).orElseGet(List::of).stream()
					.filter(income -> hasText(income.getType()))
					.forEach(income -> amounts.merge(MapperUtil.normalize(income.getType()), incomeAmount(income), BigDecimal::add));
				return amounts;
			});
	}

	private static BigDecimal incomeAmount(final CalculationIncome income) {
		final var applicant = ofNullable(income.getAmountApplicant()).orElse(BigDecimal.ZERO);
		final var coApplicant = ofNullable(income.getAmountCoApplicant()).orElse(BigDecimal.ZERO);
		return applicant.add(coApplicant);
	}

	private Optional<Calculation> latestCalculationBefore(final String municipalityId, final String errandId, final String partyId, final YearMonth applicationMonth) {
		final var referenceDate = applicationMonth.atDay(1);
		final var start = referenceDate.minusMonths(lookbackMonths);

		final var calculations = lifecareIntegratorIntegration.getCalculations(municipalityId, errandId, partyId, start, referenceDate).stream()
			.filter(calculation -> (periodOf(calculation) != null) && periodOf(calculation).isBefore(applicationMonth))
			.toList();

		return latestCalculation(calculations);
	}

	public PreviousHousehold previousHousehold(final String municipalityId, final String errandId, final String partyId, final YearMonth applicationMonth) {
		final var latest = latestCalculationBefore(municipalityId, errandId, partyId, applicationMonth);
		final var persons = latest
			.map(Calculation::getPersons)
			.orElseGet(List::of);
		final var partyIds = persons.stream()
			.map(CalculationPerson::getPartyId)
			.filter(StringUtils::hasText)
			.collect(toSet());
		final var partyIdsComplete = persons.stream().allMatch(person -> hasText(person.getPartyId()));
		final var normSum = latest.map(Calculation::getNormSum).orElse(null);
		final var housingCost = latest
			.map(Calculation::getExpenses)
			.orElseGet(List::of).stream()
			.filter(expense -> isHousing(expense.getType()))
			.map(LifecareCaseService::expenseAmount)
			.filter(Objects::nonNull)
			.reduce(BigDecimal::add)
			.orElse(null);

		return new PreviousHousehold(partyIds, partyIdsComplete, persons.size(), normSum, housingCost,
			latest.map(Calculation::getNorm).orElse(null));
	}

	public PreviousFamily previousFamily(final String municipalityId, final String errandId, final String partyId, final YearMonth applicationMonth) {
		final var latest = latestCalculationBefore(municipalityId, errandId, partyId, applicationMonth);
		final var members = latest
			.map(Calculation::getPersons)
			.orElseGet(List::of).stream()
			.map(person -> new PreviousFamily.Member(person.getPartyId(), person.getName(),
				person.getDeviationFromDate(), person.getDeviationToDate()))
			.toList();
		final var complete = members.stream().allMatch(member -> hasText(member.partyId()));
		return new PreviousFamily(members, complete, latest.map(Calculation::getCommonHouseholdCost).orElse(null));
	}

	// The norm is computed in Lifecare and this month's calculation does not exist yet, so last month's amounts
	// are carried forward. A member Lifecare has never calculated for gets none.
	public Map<String, BigDecimal> previousPersonAmounts(final String municipalityId, final String errandId, final String partyId, final YearMonth applicationMonth) {
		final var amounts = new HashMap<String, BigDecimal>();
		latestCalculationBefore(municipalityId, errandId, partyId, applicationMonth)
			.map(Calculation::getPersons)
			.orElseGet(List::of)
			.forEach(person -> {
				final var memberPartyId = person.getPartyId();
				final var amount = person.getAmount();
				if (hasText(memberPartyId) && (amount != null)) {
					amounts.putIfAbsent(memberPartyId, amount);
				}
			});
		return amounts;
	}

	public Map<String, BigDecimal> previousExpenseAmounts(final String municipalityId, final String errandId, final String partyId, final YearMonth applicationMonth) {
		final var latest = latestCalculationBefore(municipalityId, errandId, partyId, applicationMonth);
		final var amounts = new HashMap<String, BigDecimal>();
		latest.map(Calculation::getExpenses).orElseGet(List::of)
			.forEach(expense -> ExpenseTypeMapper.costTypeForFamilyCareName(expense.getType()).ifPresent(costType -> {
				final var amount = expenseAmount(expense);
				if (amount != null) {
					amounts.merge(costType, amount, BigDecimal::add);
				}
			}));
		return amounts;
	}

	private static boolean isHousing(final String type) {
		return ExpenseTypeMapper.costTypeForFamilyCareName(type).filter("RENT"::equals).isPresent();
	}

	private static BigDecimal expenseAmount(final CalculationExpense expense) {
		return ofNullable(expense.getApprovedAmount()).orElseGet(expense::getAppliedAmount);
	}

	private static Optional<Decision> latestDecision(final List<Decision> decisions) {
		return decisions.stream()
			.filter(decision -> periodOf(decision) != null)
			.max(comparing(LifecareCaseService::periodOf));
	}

	private static boolean hasCoApplicant(final Decision decision) {
		return flaggedCoApplicant(decision).isPresent() || namedCoApplicant(decision).isPresent();
	}

	private static Optional<String> flaggedCoApplicant(final Decision decision) {
		return ofNullable(details(decision).getPersons()).orElseGet(List::of).stream()
			.filter(person -> Boolean.TRUE.equals(person.getCoApplicant()))
			.map(RelatedPerson::getPartyId)
			.filter(StringUtils::hasText)
			.findFirst();
	}

	// FamilyCare's coApplicant is the co-applicant's name, not an identity, so it is passed on as it came.
	private static Optional<String> namedCoApplicant(final Decision decision) {
		return ofNullable(details(decision).getCoApplicant()).filter(StringUtils::hasText);
	}

	private static FamilyCareDecisionDetails details(final Decision decision) {
		return ofNullable(decision.getFamilyCareDetails()).orElseGet(FamilyCareDecisionDetails::new);
	}

	private static Optional<Calculation> latestCalculation(final List<Calculation> calculations) {
		return calculations.stream()
			.filter(calculation -> periodOf(calculation) != null)
			.max(comparing(LifecareCaseService::periodOf));
	}

	private static YearMonth periodOf(final Calculation calculation) {
		return toYearMonth(calculation.getToDate()).or(() -> toYearMonth(calculation.getFromDate())).orElse(null);
	}

	private static List<YearMonth> monthsCovered(final Decision decision) {
		final var from = toYearMonth(decision.getValidFrom());
		final var to = toYearMonth(decision.getValidTo());
		if (from.isPresent() && to.isPresent()) {
			final var months = new ArrayList<YearMonth>();
			var cursor = from.get();
			final var last = to.get();
			while (!cursor.isAfter(last) && months.size() < MAX_MONTHS_PER_DECISION) {
				months.add(cursor);
				cursor = cursor.plusMonths(1);
			}
			return months;
		}
		return from.or(() -> to).map(List::of).orElseGet(List::of);
	}

	private static YearMonth periodOf(final Decision decision) {
		return toYearMonth(decision.getValidTo()).or(() -> toYearMonth(decision.getValidFrom())).orElse(null);
	}

	private static Optional<YearMonth> toYearMonth(final LocalDate date) {
		return ofNullable(date).map(YearMonth::from);
	}
}
