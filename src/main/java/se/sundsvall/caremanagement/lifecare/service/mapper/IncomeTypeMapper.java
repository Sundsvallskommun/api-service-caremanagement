package se.sundsvall.caremanagement.lifecare.service.mapper;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static java.util.Collections.unmodifiableMap;
import static java.util.Optional.ofNullable;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.counting;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toSet;

public final class IncomeTypeMapper {

	private static final String FAMILYCARE_OTHER_INCOME = "Övriga inkomster";

	static final Map<String, String> APPLICATION_TYPE_TO_FC_NAME = Map.of(
		"SALARY", "Lön efter skatt",
		"SWISH_DEPOSITS", "Swish/Insättningar/Överföringar",
		"OCCUPATIONAL_PENSION_INSURANCE", "Pension/SA/Livränta/Omvårdnadsbidrag",
		"CHILD_SUPPORT", "Underhållsstöd",
		"RENT_SHARE_FROM_CHILD", FAMILYCARE_OTHER_INCOME,
		"OTHER_INCOME", FAMILYCARE_OTHER_INCOME,
		"FINANCIAL_AID_OTHER_MUNICIPALITY", FAMILYCARE_OTHER_INCOME);

	// A name several income types post to ("Övriga inkomster") is dropped: it cannot be attributed to one of them.
	private static final Map<String, String> INCOME_TYPE_BY_NAME = invertUnambiguous();

	private IncomeTypeMapper() {}

	private static Map<String, String> invertUnambiguous() {
		final var forward = APPLICATION_TYPE_TO_FC_NAME;
		final Set<String> ambiguous = forward.values().stream()
			.map(MapperUtil::normalize)
			.collect(groupingBy(identity(), counting()))
			.entrySet().stream()
			.filter(entry -> entry.getValue() > 1)
			.map(Map.Entry::getKey)
			.collect(toSet());

		final var byName = new LinkedHashMap<String, String>();
		forward.forEach((incomeType, familyCareName) -> {
			final var normalized = MapperUtil.normalize(familyCareName);
			if (!ambiguous.contains(normalized)) {
				byName.put(normalized, incomeType);
			}
		});
		return unmodifiableMap(byName);
	}

	public static Optional<String> incomeTypeForFamilyCareName(final String familyCareName) {
		return ofNullable(familyCareName)
			.map(MapperUtil::normalize)
			.map(INCOME_TYPE_BY_NAME::get);
	}
}
