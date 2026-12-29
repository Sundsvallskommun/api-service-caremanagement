package se.sundsvall.caremanagement.lifecare.service.mapper;

import generated.se.sundsvall.lifecareintegrator.CalculationProposal;
import generated.se.sundsvall.lifecareintegrator.Lookup;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import se.sundsvall.caremanagement.lifecare.service.model.ApplicantRole;
import se.sundsvall.caremanagement.lifecare.service.model.ClassifiedIncome;
import se.sundsvall.caremanagement.lifecare.service.model.FamilyCareIncomeLine;
import se.sundsvall.caremanagement.lifecare.service.model.IncomeTypeTotal;
import se.sundsvall.caremanagement.lifecare.service.model.SsbtekIncome;

import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;

public final class ClassifiedIncomeToFamilyCareMapper {

	private static final String TRANSFER_ACTION_PREFIX = "TA_MED";

	// The business rules' category labels that differ from Lifecare's income type names. Only categories with exactly one
	// Lifecare counterpart are listed; the rest stay untransferable.
	private static final Map<String, String> LIFECARE_INCOME_TYPE_BY_CATEGORY = Map.of(
		"plv", "Pension/SA/Livränta/Omvårdnadsbidrag",
		"barnbidrag", "Barnbidrag/Flerbarnstillägg",
		"dagersättning", "Dagersättning från FK",
		"a-kassa/alfa", "A-kassa/Alfaersättning");

	// Income types SSBTEK never reports, so the completeness check must not wait for them. Underhållsstöd and PLV are
	// left out on purpose: SSBTEK does report them.
	private static final Set<String> NOT_REPORTED_BY_SSBTEK = Stream.of(
		"Lön efter skatt",
		"Swish/Insättningar/Överföringar",
		"Övriga inkomster",
		"Överskjutande inkomst från föregående månad")
		.map(MapperUtil::normalize)
		.collect(toSet());

	private ClassifiedIncomeToFamilyCareMapper() {}

	// The comparison period is last month's control period, so its incomes were normally transferred already; only
	// those missing from the previous calculation come along. No previous calculation drops nothing: a duplicate is
	// visible to the caseworker, a withheld income is not.
	public static List<ClassifiedIncome> withoutAlreadyTransferred(final List<ClassifiedIncome> classified, final List<String> previousTypeNames) {
		final var alreadyTransferred = ofNullable(previousTypeNames).orElseGet(List::of).stream()
			.filter(name -> (name != null) && !name.isBlank())
			.map(MapperUtil::normalize)
			.collect(toSet());

		return ofNullable(classified).orElseGet(List::of).stream()
			.filter(Objects::nonNull)
			.filter(income -> !income.isFromComparisonPeriod()
				|| lifecareTypeKey(income.calculation(), alreadyTransferred).isEmpty())
			.toList();
	}

	public static List<FamilyCareIncomeLine> toIncomeLines(final List<ClassifiedIncome> classified, final CalculationProposal proposal) {
		return toIncomeLines(classified, proposal, Map.of());
	}

	public static List<FamilyCareIncomeLine> toIncomeLines(final List<ClassifiedIncome> classified, final CalculationProposal proposal,
		final Map<String, String> childNames) {
		final var typeIdByName = MapperUtil.indexIncomeTypeIds(proposal);
		final var nameById = indexIncomeTypeNamesById(proposal);

		return ofNullable(classified).orElseGet(List::of).stream()
			.filter(Objects::nonNull)
			.filter(ClassifiedIncomeToFamilyCareMapper::isTransferable)
			.map(income -> resolve(income, typeIdByName))
			.filter(Objects::nonNull)
			.filter(resolved -> resolved.income().role() != null)
			.collect(groupingBy(resolved -> resolved.typeId() + "|" + column(resolved.income()).name(), LinkedHashMap::new, toList()))
			.values().stream()
			.map(group -> toLine(group, nameById, ofNullable(childNames).orElseGet(Map::of)))
			.toList();
	}

	private static FamilyCareIncomeLine toLine(final List<Resolved> group, final Map<Integer, String> nameById, final Map<String, String> childNames) {
		final var typeId = group.getFirst().typeId();
		final var column = column(group.getFirst().income());
		return new FamilyCareIncomeLine(typeId, nameById.get(typeId), column.name(),
			sumByColumn(group, column), MapperUtil.toOffsetDateTime(latestDateByColumn(group, column)), noteFor(group, childNames));
	}

	public static List<IncomeTypeTotal> toIncomeTypeTotals(final List<ClassifiedIncome> classified, final CalculationProposal proposal) {
		final var typeIdByName = MapperUtil.indexIncomeTypeIds(proposal);
		final var nameById = indexIncomeTypeNamesById(proposal);

		return ofNullable(classified).orElseGet(List::of).stream()
			.filter(Objects::nonNull)
			.filter(ClassifiedIncomeToFamilyCareMapper::isTransferable)
			.map(income -> resolve(income, typeIdByName))
			.filter(Objects::nonNull)
			.filter(resolved -> resolved.income().role() != null)
			.collect(groupingBy(Resolved::typeId, LinkedHashMap::new, toList()))
			.entrySet().stream()
			.map(entry -> new IncomeTypeTotal(nameById.get(entry.getKey()), totalOf(entry.getValue()), benefitsOf(entry.getValue())))
			.toList();
	}

	private static BigDecimal totalOf(final List<Resolved> group) {
		return group.stream()
			.map(Resolved::income)
			.map(SsbtekIncome::netAmount)
			.filter(Objects::nonNull)
			.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private static List<String> benefitsOf(final List<Resolved> group) {
		return group.stream()
			.map(Resolved::income)
			.map(SsbtekIncome::benefit)
			.filter(benefit -> (benefit != null) && !benefit.isBlank())
			.distinct()
			.sorted()
			.toList();
	}

	// Lifecare's calculation has income columns for the applicant and co-applicant only.
	static ApplicantRole column(final SsbtekIncome income) {
		if (income.role() == ApplicantRole.CHILD) {
			return ApplicantRole.APPLICANT;
		}
		return income.role();
	}

	private static Map<Integer, String> indexIncomeTypeNamesById(final CalculationProposal proposal) {
		return ofNullable(proposal)
			.map(CalculationProposal::getIncomeTypes)
			.orElseGet(List::of).stream()
			.filter(type -> (type.getName() != null) && (type.getId() != null))
			.collect(toMap(Lookup::getId, Lookup::getName, (first, second) -> first, LinkedHashMap::new));
	}

	public static List<String> missingPreviousIncomeTypes(final List<String> previousTypeNames,
		final List<ClassifiedIncome> classified, final CalculationProposal proposal) {

		final var covered = coveredTypeNames(classified, proposal);
		return ofNullable(previousTypeNames).orElseGet(List::of).stream()
			.filter(name -> (name != null) && !name.isBlank())
			.distinct()
			.filter(name -> !NOT_REPORTED_BY_SSBTEK.contains(MapperUtil.normalize(name)))
			.filter(name -> !covered.contains(MapperUtil.normalize(name)))
			.toList();
	}

	private static Set<String> coveredTypeNames(final List<ClassifiedIncome> classified, final CalculationProposal proposal) {
		final var typeIdByName = MapperUtil.indexIncomeTypeIds(proposal);
		return ofNullable(classified).orElseGet(List::of).stream()
			.filter(Objects::nonNull)
			.filter(ClassifiedIncomeToFamilyCareMapper::isTransferable)
			.map(income -> lifecareTypeKey(income.calculation(), typeIdByName.keySet()))
			.flatMap(Optional::stream)
			.collect(toSet());
	}

	public static List<ClassifiedIncome> untransferable(final List<ClassifiedIncome> classified, final CalculationProposal proposal) {
		final var typeIdByName = MapperUtil.indexIncomeTypeIds(proposal);
		return ofNullable(classified).orElseGet(List::of).stream()
			.filter(Objects::nonNull)
			.filter(ClassifiedIncomeToFamilyCareMapper::isTransferable)
			.filter(income -> lifecareTypeKey(income.calculation(), typeIdByName.keySet()).isEmpty())
			.toList();
	}

	// The category's own name wins; the Lifecare translation is only a fallback.
	static Optional<String> lifecareTypeKey(final String calculation, final Set<String> knownNames) {
		final var category = MapperUtil.normalize(calculation);
		return Stream.of(category, MapperUtil.normalize(LIFECARE_INCOME_TYPE_BY_CATEGORY.get(category)))
			.filter(knownNames::contains)
			.findFirst();
	}

	private static boolean isTransferable(final ClassifiedIncome classified) {
		return (classified.action() != null) && classified.action().startsWith(TRANSFER_ACTION_PREFIX)
			&& (classified.calculation() != null) && !classified.calculation().isBlank() && !"-".equals(classified.calculation());
	}

	private static Resolved resolve(final ClassifiedIncome classified, final Map<String, Integer> typeIdByName) {
		return lifecareTypeKey(classified.calculation(), typeIdByName.keySet())
			.map(key -> new Resolved(typeIdByName.get(key), classified.income()))
			.orElse(null);
	}

	private static BigDecimal sumByColumn(final List<Resolved> group, final ApplicantRole column) {
		return group.stream()
			.map(Resolved::income)
			.filter(income -> column(income) == column)
			.map(SsbtekIncome::netAmount)
			.filter(Objects::nonNull)
			.reduce(BigDecimal::add)
			.orElse(null);
	}

	private static LocalDate latestDateByColumn(final List<Resolved> group, final ApplicantRole column) {
		return group.stream()
			.map(Resolved::income)
			.filter(income -> column(income) == column)
			.map(SsbtekIncome::period)
			.filter(Objects::nonNull)
			.max(Comparator.naturalOrder())
			.orElse(null);
	}

	private static String noteFor(final List<Resolved> group, final Map<String, String> childNames) {
		return "SSBTEK: " + group.stream()
			.map(Resolved::income)
			.map(income -> describe(income) + income.childSuffix(childNames))
			.distinct()
			.collect(joining("; "));
	}

	private static String describe(final SsbtekIncome income) {
		return Stream.of(income.benefit(), income.subBenefit(), income.amountType())
			.filter(Objects::nonNull)
			.filter(value -> !value.isBlank())
			.collect(joining(" / "));
	}

	private record Resolved(Integer typeId, SsbtekIncome income) {
	}
}
