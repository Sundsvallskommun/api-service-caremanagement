package se.sundsvall.caremanagement.types.financialassistance.configuration;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import se.sundsvall.caremanagement.types.financialassistance.api.model.TypeOption;

import static java.util.Optional.ofNullable;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toMap;
import static org.springframework.util.StringUtils.hasText;

public final class FinancialAssistanceLabels {

	private FinancialAssistanceLabels() {}

	private static final Map<String, String> ROLE_DISPLAY_NAME = Map.of(
		"APPLICANT", "Sökande",
		"CO_APPLICANT", "Medsökande",
		"CHILD", "Barn",
		"VISITATION_CHILD", "Umgängesbarn");

	private static final Map<String, String> NORM_TYPE_DISPLAY_NAME = Map.of(
		"NATIONAL_NORM", "Riksnorm",
		"OTHER_NORM", "Annan norm");

	private static final Map<String, TypeOption> COST_OPTION = byCode(FinancialAssistanceTypes.COST_TYPES);
	private static final Map<String, TypeOption> INCOME_OPTION = byCode(FinancialAssistanceTypes.INCOME_TYPES);

	public static String roleDisplayName(final String role) {
		return lookup(ROLE_DISPLAY_NAME, role);
	}

	public static String normTypeDisplayName(final String normType) {
		return lookup(NORM_TYPE_DISPLAY_NAME, normType);
	}

	private static String lookup(final Map<String, String> labels, final String code) {
		if (!hasText(code)) {
			return null;
		}
		return labels.get(code);
	}

	public static String costDisplayName(final String costType) {
		return displayName(COST_OPTION, costType);
	}

	public static String applicationIncomeDisplayName(final String incomeType) {
		if (!hasText(incomeType)) {
			return null;
		}
		return ofNullable(INCOME_OPTION.get(incomeType))
			.flatMap(option -> ofNullable(option.getExternalDisplayName()).filter(label -> hasText(label)).or(() -> firstLabel(option)))
			.orElse(incomeType);
	}

	private static String displayName(final Map<String, TypeOption> options, final String code) {
		if (!hasText(code)) {
			return null;
		}
		return ofNullable(options.get(code))
			.flatMap(FinancialAssistanceLabels::firstLabel)
			.orElse(code);
	}

	private static Optional<String> firstLabel(final TypeOption option) {
		return ofNullable(option.getInternalDisplayName()).filter(label -> hasText(label))
			.or(() -> ofNullable(option.getExternalDisplayName()).filter(label -> hasText(label)));
	}

	private static Map<String, TypeOption> byCode(final List<TypeOption> options) {
		return options.stream()
			.filter(option -> hasText(option.getCode()))
			.collect(toMap(TypeOption::getCode, identity(), (first, _) -> first));
	}
}
