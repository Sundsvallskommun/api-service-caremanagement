package se.sundsvall.caremanagement.lifecare.service.mapper;

import generated.se.sundsvall.lifecareintegrator.CalculationProposal;
import generated.se.sundsvall.lifecareintegrator.Lookup;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import se.sundsvall.caremanagement.lifecare.service.model.ApplicationIncome;
import se.sundsvall.caremanagement.lifecare.service.model.ApplicationIncomeLines;
import se.sundsvall.caremanagement.lifecare.service.model.FamilyCareIncomeLine;

import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.toMap;

public final class ApplicationIncomeToFamilyCareMapper {

	static final String RECIPIENT_APPLICANT = "APPLICANT";
	static final String RECIPIENT_CO_APPLICANT = "CO_APPLICANT";
	static final String NOTE_PREFIX = "Ansökan: ";

	private ApplicationIncomeToFamilyCareMapper() {}

	public static ApplicationIncomeLines toIncomeLines(final List<ApplicationIncome> incomes, final CalculationProposal proposal) {
		final var typeIdByName = MapperUtil.indexIncomeTypeIds(proposal);
		final var nameById = indexIncomeTypeNamesById(proposal);

		final var groups = new LinkedHashMap<String, List<Resolved>>();
		final var untransferable = new ArrayList<ApplicationIncome>();
		ofNullable(incomes).orElseGet(List::of).stream()
			.filter(Objects::nonNull)
			.filter(income -> hasAmount(income.amount()))
			.forEach(income -> ofNullable(IncomeTypeMapper.APPLICATION_TYPE_TO_FC_NAME.get(income.incomeType()))
				.map(MapperUtil::normalize)
				.map(typeIdByName::get)
				.ifPresentOrElse(
					typeId -> groups.computeIfAbsent(typeId + "|" + recipient(income), _ -> new ArrayList<>()).add(new Resolved(typeId, income)),
					() -> untransferable.add(income)));

		final var lines = groups.values().stream()
			.map(group -> toLine(group, nameById))
			.toList();
		return new ApplicationIncomeLines(lines, List.copyOf(untransferable));
	}

	private static FamilyCareIncomeLine toLine(final List<Resolved> group, final Map<Integer, String> nameById) {
		final var typeId = group.getFirst().typeId();
		final var amount = group.stream().map(resolved -> resolved.income().amount()).reduce(BigDecimal.ZERO, BigDecimal::add);
		final var latest = group.stream()
			.map(resolved -> resolved.income().date())
			.filter(Objects::nonNull)
			.max(Comparator.naturalOrder())
			.orElse(null);
		return new FamilyCareIncomeLine(typeId, nameById.get(typeId), recipient(group.getFirst().income()), amount, MapperUtil.toOffsetDateTime(latest), note(group));
	}

	private static String note(final List<Resolved> group) {
		return group.stream()
			.map(resolved -> ofNullable(resolved.income().label()).orElse(resolved.income().incomeType()))
			.distinct()
			.collect(joining(", ", NOTE_PREFIX, ""));
	}

	private static String recipient(final ApplicationIncome income) {
		if (RECIPIENT_CO_APPLICANT.equals(income.recipient())) {
			return RECIPIENT_CO_APPLICANT;
		}
		return RECIPIENT_APPLICANT;
	}

	private static boolean hasAmount(final BigDecimal amount) {
		return (amount != null) && (amount.signum() != 0);
	}

	private static Map<Integer, String> indexIncomeTypeNamesById(final CalculationProposal proposal) {
		return ofNullable(proposal)
			.map(CalculationProposal::getIncomeTypes)
			.orElseGet(List::of).stream()
			.filter(type -> (type.getName() != null) && (type.getId() != null))
			.collect(toMap(Lookup::getId, Lookup::getName, (first, _) -> first, LinkedHashMap::new));
	}

	private record Resolved(Integer typeId, ApplicationIncome income) {}
}
