package se.sundsvall.caremanagement.lifecare.service.mapper;

import generated.se.sundsvall.lifecareintegrator.CalculationProposal;
import generated.se.sundsvall.lifecareintegrator.Lookup;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static java.util.Collections.unmodifiableMap;
import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.toMap;

public final class ExpenseTypeMapper {

	public static final String BUCKET_SPECIAL_EXPENSE = "SPECIAL_EXPENSE";

	private static final Map<String, String> FAMILYCARE_NAME_BY_COST_TYPE = Map.ofEntries(
		Map.entry("RENT", "Boendekostnad"),
		Map.entry("ELECTRICITY", "El 1"),
		Map.entry("ELECTRICITY_2", "El 2"),
		Map.entry("HOME_INSURANCE", "Hemförsäkring"),
		Map.entry("UNEMPLOYMENT_FUND", "A-kasseavgift"),
		Map.entry("UNION_FEE", "Fackavgift"),
		Map.entry("TRAVEL_APPROVED", "Arbetsresor"),
		// FamilyCare has no row for medical transport: no id resolves, so it is skipped until the business places it.
		Map.entry("TRAVEL_MEDICAL_TRANSPORT", "Sjukresor"),
		Map.entry("MEDICAL_CARE", "Läkarvård"),
		Map.entry("MEDICINE", "Medicin"),
		Map.entry("CHILDCARE_FEE", "Barnomsorgsavgift"),
		Map.entry("GLASSES", "Glasögon"),
		Map.entry("VISITATION_COST", "Kostnad i samband med umgänge"),
		Map.entry("DENTAL_CARE", "Tandvård"),
		Map.entry("OTHER", "Övriga utgifter"));

	private static final Map<String, String> COST_TYPE_BY_FAMILYCARE_NAME = invert(FAMILYCARE_NAME_BY_COST_TYPE);

	private ExpenseTypeMapper() {}

	private static Map<String, String> invert(final Map<String, String> nameByCostType) {
		return unmodifiableMap(nameByCostType.entrySet().stream()
			.collect(toMap(entry -> MapperUtil.normalize(entry.getValue()), Map.Entry::getKey, (first, second) -> first, LinkedHashMap::new)));
	}

	static Map<String, String> familyCareNameByCostType() {
		return FAMILYCARE_NAME_BY_COST_TYPE;
	}

	static Map<String, String> costTypeByFamilyCareName() {
		return COST_TYPE_BY_FAMILYCARE_NAME;
	}

	public static Optional<String> costTypeForFamilyCareName(final String familyCareName) {
		return ofNullable(familyCareName).map(MapperUtil::normalize).map(COST_TYPE_BY_FAMILYCARE_NAME::get);
	}

	public static Optional<Integer> resolveExpenseTypeId(final String costType, final CalculationProposal proposal, final String bucket) {
		final var familyCareName = FAMILYCARE_NAME_BY_COST_TYPE.get(costType);
		if (familyCareName == null) {
			return Optional.empty();
		}
		final Map<String, Integer> catalogue;
		if (BUCKET_SPECIAL_EXPENSE.equals(bucket)) {
			catalogue = specialIdByName(proposal);
		} else {
			catalogue = idByName(proposal);
		}
		return ofNullable(catalogue.get(MapperUtil.normalize(familyCareName)));
	}

	private static Map<String, Integer> idByName(final CalculationProposal proposal) {
		return ofNullable(proposal)
			.map(CalculationProposal::getExpenseTypes)
			.orElseGet(List::of).stream()
			.filter(type -> (type.getName() != null) && (type.getId() != null))
			.collect(toMap(type -> MapperUtil.normalize(type.getName()), Lookup::getId, (first, second) -> first));
	}

	private static Map<String, Integer> specialIdByName(final CalculationProposal proposal) {
		return ofNullable(proposal)
			.map(CalculationProposal::getSpecialExpenseTypes)
			.orElseGet(List::of).stream()
			.filter(type -> (type.getName() != null) && (type.getId() != null))
			.collect(toMap(type -> MapperUtil.normalize(type.getName()), Lookup::getId, (first, second) -> first));
	}
}
