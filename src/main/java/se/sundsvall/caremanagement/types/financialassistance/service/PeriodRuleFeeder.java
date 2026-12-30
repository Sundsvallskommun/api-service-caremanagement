package se.sundsvall.caremanagement.types.financialassistance.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.service.model.ClassifiedIncome;
import se.sundsvall.caremanagement.lifecare.service.model.SsbtekIncome;
import se.sundsvall.caremanagement.types.financialassistance.api.model.DayCheckBasis;
import se.sundsvall.caremanagement.types.financialassistance.api.model.EconomicDecisionPeriod;

import static java.util.Optional.ofNullable;

@Service
public class PeriodRuleFeeder {

	private static final String BENEFIT_DAY_ALLOWANCE = "dagersättning";

	private static final Set<String> DAY_BENEFIT_SUB_BENEFITS = Set.of(
		"arbetsmarknadspolitiskt program", "arbetsmarknadspolitiskt pgm", BENEFIT_DAY_ALLOWANCE);

	private static final Set<String> DAY_BENEFIT_AMOUNT_TYPES = Set.of(
		"aktivitetsstöd", "etableringsersättning", "bostadsersättning", "etableringstillägg", "utvecklingsersättning");

	static final int MAX_GUARANTEE_DAYS = 450;

	private static final String RULE_KEY = "DAGERSATTNING";
	private static final String SOURCE_KEY_MISSING_PAYMENT = RULE_KEY + ":SAKNAS:%s";

	private final PeriodRulesService periodRulesService;

	PeriodRuleFeeder(final PeriodRulesService periodRulesService) {
		this.periodRulesService = periodRulesService;
	}

	// null in either half means unread, and an unread gate stops the table without a warning.
	private record Gate(Boolean economicDecision, Boolean allDaysConsumed) {}

	public List<WarningService.WarningInput> periodWarnings(final String municipalityId, final YearMonth controlMonth,
		final List<ClassifiedIncome> classified, final DayCheckBasis basis) {

		final var control = periodIncomes(ofNullable(classified).orElseGet(List::of));
		final var gate = gate(controlMonth, basis);
		final var payments = control.stream().filter(PeriodRuleFeeder::isDayBenefit).toList();

		if (payments.isEmpty()) {
			// FK split a payment over several detail rows, so it cannot be classified. It may well be the activity support,
			// so calling that missing would be a fabricated finding.
			if (control.stream().anyMatch(PeriodRuleFeeder::isUnclassifiableDayAllowance)) {
				return List.of();
			}
			final var verdict = periodRulesService.dayCheck(municipalityId,
				new PeriodRulesService.DayCheck(gate.economicDecision(), gate.allDaysConsumed(), false, null, null, null, null));
			return warning(SOURCE_KEY_MISSING_PAYMENT.formatted(controlMonth), verdict).stream().toList();
		}

		final var warnings = new ArrayList<WarningService.WarningInput>();
		payments.forEach(payment -> warning(sourceKey(payment),
			periodRulesService.dayCheck(municipalityId, paymentCheck(gate, payment))).ifPresent(warnings::add));
		return List.copyOf(warnings);
	}

	private static PeriodRulesService.DayCheck paymentCheck(final Gate gate, final SsbtekIncome payment) {
		if (!wholeMonth(payment)) {
			return new PeriodRulesService.DayCheck(gate.economicDecision(), gate.allDaysConsumed(), true, false, payment.days(), null, null);
		}
		// The month the payment covers, not the month it was paid in.
		final var nonRedDays = NonRedDayCalendar.nonRedDays(YearMonth.from(payment.periodFrom()));
		return new PeriodRulesService.DayCheck(gate.economicDecision(), gate.allDaysConsumed(), true, true, payment.days(),
			nonRedDays.count(), nonRedDays.alternativeCount());
	}

	private static Gate gate(final YearMonth controlMonth, final DayCheckBasis basis) {
		final var facts = ofNullable(basis);
		final var economicDecision = facts.map(DayCheckBasis::getEconomicDecisionPeriods)
			.map(periods -> periods.stream().filter(Objects::nonNull).anyMatch(period -> overlaps(period, controlMonth)))
			.orElse(null);
		final var allDaysConsumed = facts.map(PeriodRuleFeeder::allDaysConsumed).orElse(null);
		return new Gate(economicDecision, allDaysConsumed);
	}

	private static Boolean allDaysConsumed(final DayCheckBasis basis) {
		final var byCount = ofNullable(basis.getConsumedDays()).map(days -> days >= MAX_GUARANTEE_DAYS);
		if (Boolean.TRUE.equals(basis.getAllDaysConsumed()) || byCount.orElse(false)) {
			return true;
		}
		return ofNullable(basis.getAllDaysConsumed()).or(() -> byCount).orElse(null);
	}

	private static boolean overlaps(final EconomicDecisionPeriod period, final YearMonth month) {
		final var startsInTime = ofNullable(period.fromDate()).map(from -> !from.isAfter(month.atEndOfMonth())).orElse(true);
		final var endsInTime = ofNullable(period.toDate()).map(to -> !to.isBefore(month.atDay(1))).orElse(true);
		return startsInTime && endsInTime;
	}

	private static List<SsbtekIncome> periodIncomes(final List<ClassifiedIncome> classified) {
		return classified.stream()
			.filter(income -> !income.isFromComparisonPeriod())
			.map(ClassifiedIncome::income)
			.filter(Objects::nonNull)
			.toList();
	}

	private static boolean isDayBenefit(final SsbtekIncome income) {
		return BENEFIT_DAY_ALLOWANCE.equals(normalize(income.benefit()))
			&& DAY_BENEFIT_SUB_BENEFITS.contains(normalize(income.subBenefit()))
			&& DAY_BENEFIT_AMOUNT_TYPES.contains(normalize(income.amountType()));
	}

	private static boolean isUnclassifiableDayAllowance(final SsbtekIncome income) {
		return BENEFIT_DAY_ALLOWANCE.equals(normalize(income.benefit())) && (income.subBenefit() == null) && (income.amountType() == null);
	}

	private static String normalize(final String value) {
		return ofNullable(value).map(text -> text.trim().toLowerCase(Locale.ROOT)).orElse("");
	}

	private static boolean wholeMonth(final SsbtekIncome income) {
		return hasPeriod(income) && YearMonth.from(income.periodFrom()).equals(YearMonth.from(income.periodTo()));
	}

	private static boolean hasPeriod(final SsbtekIncome income) {
		return (income.periodFrom() != null) && (income.periodTo() != null);
	}

	private static String sourceKey(final SsbtekIncome income) {
		return RULE_KEY + ":" + ofNullable(income.periodFrom()).map(LocalDate::toString).orElseGet(
			() -> ofNullable(income.period()).map(LocalDate::toString).orElse("okand-period"));
	}

	private static Optional<WarningService.WarningInput> warning(final String sourceKey, final PeriodRulesService.PeriodVerdict verdict) {
		if (!verdict.warning()) {
			return Optional.empty();
		}
		return Optional.of(new WarningService.WarningInput(WarningService.TYPE_SSBTEK_DAY_CHECK, sourceKey, verdict.rule()));
	}
}
