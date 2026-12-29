package se.sundsvall.caremanagement.types.financialassistance.service.mapper;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationView;
import se.sundsvall.caremanagement.lifecare.service.model.DecisionView;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CalculationDraft;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormExpenseRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.PreviousDecision;
import se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceTypes;

import static java.util.Optional.ofNullable;
import static org.springframework.util.StringUtils.hasText;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceLabels.costDisplayName;

public final class ProposalMapper {

	public static final String OUTCOME_BIFALL = "BIFALL";
	public static final String OUTCOME_DELAVSLAG = "DELAVSLAG";
	public static final String OUTCOME_AVSLAG = "AVSLAG";

	private ProposalMapper() {}

	public record PartialRejection(String sourceKey, String label, BigDecimal appliedAmount, BigDecimal rejectedAmount) {}

	public static BigDecimal estimatedAmount(final CalculationDraft draft, final BigDecimal normSum) {
		return normSum
			.add(orZero(draft.getExpenseSum()))
			.add(orZero(draft.getSpecialExpenseSum()))
			.subtract(orZero(draft.getIncomeSum()));
	}

	public static String outcome(final BigDecimal estimatedAmount, final List<PartialRejection> partiallyRejected) {
		if (estimatedAmount.signum() <= 0) {
			return OUTCOME_AVSLAG;
		}
		if (partiallyRejected.isEmpty()) {
			return OUTCOME_BIFALL;
		}
		return OUTCOME_DELAVSLAG;
	}

	public static List<PartialRejection> partiallyRejectedExpenses(final CalculationDraft draft) {
		return Stream.concat(orEmpty(draft.getExpenses()).stream(), orEmpty(draft.getSpecialExpenses()).stream())
			.filter(row -> !row.isDeleted())
			.filter(row -> row.getAppliedAmount() != null)
			.filter(row -> orZero(row.getEffectiveAmount()).compareTo(row.getAppliedAmount()) < 0)
			.map(row -> new PartialRejection(expenseSourceKey(row), expenseLabel(row), row.getAppliedAmount(), row.getAppliedAmount().subtract(orZero(row.getEffectiveAmount()))))
			.toList();
	}

	// Summed per type, since the Lifecare listing carries no sub type, and compared as magnitudes, whatever sign
	// FamilyCare gives them.
	public static List<PartialRejection> partiallyRejectedExpenses(final CalculationView calculation) {
		final var applied = new LinkedHashMap<String, BigDecimal>();
		final var approved = new LinkedHashMap<String, BigDecimal>();
		final var names = new LinkedHashMap<String, String>();
		Stream.concat(orEmpty(calculation.expenses()).stream(), orEmpty(calculation.specialExpenses()).stream())
			.filter(Objects::nonNull)
			.filter(row -> hasText(row.type()) && (row.appliedAmount() != null))
			.forEach(row -> {
				final var type = row.type().trim();
				final var key = type.toLowerCase(Locale.ROOT);
				names.putIfAbsent(key, type);
				applied.merge(key, row.appliedAmount().abs(), BigDecimal::add);
				approved.merge(key, orZero(row.approvedAmount()).abs(), BigDecimal::add);
			});
		return names.entrySet().stream()
			.filter(entry -> approved.get(entry.getKey()).compareTo(applied.get(entry.getKey())) < 0)
			.map(entry -> new PartialRejection(lifecareExpenseSourceKey(entry.getValue()), entry.getValue(), applied.get(entry.getKey()),
				applied.get(entry.getKey()).subtract(approved.get(entry.getKey()))))
			.toList();
	}

	static String lifecareExpenseSourceKey(final String lifecareType) {
		return FinancialAssistanceTypes.COST_TYPES.stream()
			.filter(option -> hasText(option.getCode()) && lifecareType.equalsIgnoreCase(costDisplayName(option.getCode())))
			.map(option -> option.getCode())
			.findFirst()
			.orElseGet(() -> "lifecare:" + lifecareType.toLowerCase(Locale.ROOT));
	}

	public static String expenseLabel(final NormExpenseRow row) {
		final var label = ofNullable(costDisplayName(row.getCostType())).orElse("Utgift");
		final var detail = Stream.of(row.getOtherSubType(), row.getSpecification())
			.filter(text -> hasText(text))
			.findFirst();
		return label + detail.map(text -> " (" + text + ")").orElse("");
	}

	public static String expenseSourceKey(final NormExpenseRow row) {
		final var costType = ofNullable(row.getCostType()).orElse("");
		if (hasText(row.getOtherSubType())) {
			return costType + ":" + row.getOtherSubType();
		}
		return costType;
	}

	public static String plain(final BigDecimal amount) {
		return orZero(amount).stripTrailingZeros().toPlainString();
	}

	// FamilyCare carries the decision type as free text and no category; the match is still to be verified against the
	// municipality's own type names.
	public static boolean isRecoveryClaim(final DecisionView decision) {
		return ofNullable(decision.type())
			.map(type -> type.toLowerCase(Locale.ROOT))
			.filter(type -> type.contains("återbetalning") || type.contains("återkrav"))
			.filter(type -> !type.contains("eftergift"))
			.isPresent();
	}

	// The type only: the reason is free text and deliberately not read.
	public static boolean isAdvanceOnBenefit(final DecisionView decision) {
		return ofNullable(decision.type())
			.filter(type -> type.toLowerCase(Locale.ROOT).contains("förskott"))
			.isPresent();
	}

	// Lifecare keeps separate reasons for rejections. The previous side is read from its type name ("…, avslag"); a partial
	// grant counts as a grant.
	public static boolean reasonCarriesOver(final Optional<String> outcome, final DecisionView previous) {
		if (outcome.isEmpty()) {
			return true;
		}
		final var previousIsAvslag = ofNullable(previous.type())
			.map(type -> type.toLowerCase(Locale.ROOT).contains("avslag"))
			.orElse(false);
		return previousIsAvslag == OUTCOME_AVSLAG.equals(outcome.get());
	}

	public static PreviousDecision toPreviousDecision(final DecisionView view) {
		return PreviousDecision.create()
			.withType(view.type())
			.withReason(view.reason())
			.withCoApplicant(view.coApplicant())
			.withCoApplicantReason(view.reasonCoApplicant())
			.withPeriodFrom(view.fromDate())
			.withPeriodTo(view.toDate())
			.withAmount(view.amount())
			.withDate(view.date());
	}

	private static BigDecimal orZero(final BigDecimal amount) {
		return ofNullable(amount).orElse(BigDecimal.ZERO);
	}

	private static <T> List<T> orEmpty(final List<T> list) {
		return ofNullable(list).orElseGet(List::of);
	}
}
