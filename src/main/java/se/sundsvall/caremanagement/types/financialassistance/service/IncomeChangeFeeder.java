package se.sundsvall.caremanagement.types.financialassistance.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.lifecare.service.model.IncomeTypeTotal;
import se.sundsvall.caremanagement.operaton.service.ProcessService;

import static java.util.Optional.ofNullable;

@Service
public class IncomeChangeFeeder {

	static final String DECISION_KEY = "Decision_inkomstTroskel";
	// Both texts start with the type name and a colon: the warning is keyed on it, so a type keeps one warning whether
	// it is new or changed.
	static final String NEW_INCOME_TEMPLATE = "%s: ny inkomst sedan föregående normberäkning, %s kr – kontrollera summan";
	static final String CHANGED_TEMPLATE = "%s: %s kr i föregående normberäkning → %s kr nu";
	static final String RULE_SEPARATOR = " – ";

	// The table's own default row, used when the table cannot be asked.
	static final int DEFAULT_THRESHOLD_PERCENT = 12;
	private static final int EXACT = 0;

	private static final String INPUT_BENEFIT = "forman";
	private static final String OUTPUT_THRESHOLD = "troskelProcent";
	private static final String OUTPUT_RULE = "regel";
	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

	private static final Logger LOG = LoggerFactory.getLogger(IncomeChangeFeeder.class);

	private final ProcessService processService;

	IncomeChangeFeeder(final ProcessService processService) {
		this.processService = processService;
	}

	// 0 compares the amounts exactly, a negative value not at all, anything else is a tolerance in percent.
	record Threshold(int percent, String rule) {

		static Threshold defaults() {
			return new Threshold(DEFAULT_THRESHOLD_PERCENT, null);
		}
	}

	public List<String> incomeChangeWarnings(final String municipalityId, final List<IncomeTypeTotal> current, final Optional<Map<String, BigDecimal>> previous) {
		return changeWarnings(current, previous, total -> threshold(municipalityId, total.benefits()));
	}

	static List<String> changeWarnings(final List<IncomeTypeTotal> current, final Optional<Map<String, BigDecimal>> previous,
		final Function<IncomeTypeTotal, Threshold> thresholds) {
		return ofNullable(previous).flatMap(Function.identity())
			.map(previousAmounts -> ofNullable(current).orElseGet(List::of).stream()
				.filter(Objects::nonNull)
				.filter(total -> StringUtils.hasText(total.typeName()))
				.map(total -> warningFor(total, previousAmounts.get(total.key()), thresholds))
				.flatMap(Optional::stream)
				.toList())
			.orElseGet(List::of);
	}

	private static Optional<String> warningFor(final IncomeTypeTotal total, final BigDecimal previousAmount, final Function<IncomeTypeTotal, Threshold> thresholds) {
		final var currentAmount = ofNullable(total.amount()).orElse(BigDecimal.ZERO);
		final var previous = ofNullable(previousAmount).orElse(BigDecimal.ZERO);
		if (previous.signum() == 0) {
			return newIncome(total, currentAmount, thresholds);
		}
		if (currentAmount.compareTo(previous) == 0) {
			return Optional.empty();
		}
		final var threshold = thresholds.apply(total);
		if (!exceeds(previous, currentAmount, threshold)) {
			return Optional.empty();
		}
		final var text = CHANGED_TEMPLATE.formatted(total.typeName(), plain(previous), plain(currentAmount));
		return Optional.of(ofNullable(threshold.rule()).map(rule -> text + RULE_SEPARATOR + rule).orElse(text));
	}

	private static Optional<String> newIncome(final IncomeTypeTotal total, final BigDecimal currentAmount, final Function<IncomeTypeTotal, Threshold> thresholds) {
		if ((currentAmount.signum() <= 0) || (thresholds.apply(total).percent() < EXACT)) {
			return Optional.empty();
		}
		return Optional.of(NEW_INCOME_TEMPLATE.formatted(total.typeName(), plain(currentAmount)));
	}

	private static boolean exceeds(final BigDecimal previous, final BigDecimal current, final Threshold threshold) {
		if (threshold.percent() < EXACT) {
			return false;
		}
		if (threshold.percent() == EXACT) {
			return current.compareTo(previous) != 0;
		}
		// Without division, so no rounded percent can hide a change.
		final var change = current.subtract(previous).abs().multiply(HUNDRED);
		return change.compareTo(previous.abs().multiply(BigDecimal.valueOf(threshold.percent()))) > 0;
	}

	private Threshold threshold(final String municipalityId, final List<String> benefits) {
		final var benefit = ofNullable(benefits).orElseGet(List::of).stream()
			.filter(StringUtils::hasText)
			.sorted()
			.findFirst();
		if (benefit.isEmpty()) {
			return Threshold.defaults();
		}
		try {
			final var rows = processService.evaluateDecision(municipalityId, DECISION_KEY, Map.of(INPUT_BENEFIT, benefit.get()));
			return ofNullable(rows).orElseGet(List::of).stream()
				.findFirst()
				.map(IncomeChangeFeeder::toThreshold)
				.orElseGet(Threshold::defaults);
		} catch (final RuntimeException e) {
			LOG.warn("Income threshold rules ({}) unavailable — comparing with the default {} %", DECISION_KEY, DEFAULT_THRESHOLD_PERCENT, e);
			return Threshold.defaults();
		}
	}

	private static Threshold toThreshold(final Map<String, Object> row) {
		final var percent = ofNullable(row.get(OUTPUT_THRESHOLD))
			.map(Object::toString)
			.map(value -> new BigDecimal(value.trim()).intValue())
			.orElse(DEFAULT_THRESHOLD_PERCENT);
		final var rule = ofNullable(row.get(OUTPUT_RULE))
			.map(Object::toString)
			.filter(StringUtils::hasText)
			.orElse(null);
		return new Threshold(percent, rule);
	}

	private static String plain(final BigDecimal amount) {
		return amount.stripTrailingZeros().toPlainString();
	}
}
