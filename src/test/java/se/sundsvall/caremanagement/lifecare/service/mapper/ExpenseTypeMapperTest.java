package se.sundsvall.caremanagement.lifecare.service.mapper;

import generated.se.sundsvall.lifecareintegrator.CalculationProposal;
import generated.se.sundsvall.lifecareintegrator.Lookup;
import java.util.List;
import org.junit.jupiter.api.Test;
import se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceTypes;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.caremanagement.lifecare.service.mapper.ExpenseTypeMapper.BUCKET_SPECIAL_EXPENSE;

class ExpenseTypeMapperTest {

	@Test
	void theCostTypeAndNameMapsAreExactInverses() {
		final var nameByCostType = ExpenseTypeMapper.familyCareNameByCostType();
		final var costTypeByName = ExpenseTypeMapper.costTypeByFamilyCareName();

		assertThat(costTypeByName).hasSameSizeAs(nameByCostType);
		assertThat(nameByCostType).allSatisfy((costType, name) -> assertThat(costTypeByName)
			.containsEntry(MapperUtil.normalize(name), costType));
	}

	private static CalculationProposal proposalWith(final Lookup... types) {
		return new CalculationProposal().expenseTypes(List.of(types));
	}

	@Test
	void namesAgreeWithTheFinancialAssistanceCostCatalogue() {
		// The mapper cannot read FinancialAssistanceTypes without a module cycle, so the tables are held together here.
		final var expected = FinancialAssistanceTypes.COST_TYPES.stream()
			.filter(option -> option.getInternalDisplayName() != null)
			.collect(java.util.stream.Collectors.toMap(option -> option.getCode(), option -> option.getInternalDisplayName()));

		assertThat(ExpenseTypeMapper.familyCareNameByCostType()).containsExactlyInAnyOrderEntriesOf(expected);
	}

	@Test
	void resolvesKnownCostTypeToMatchingExpenseTypeId() {
		final var proposal = proposalWith(
			new Lookup().id(42).name("Boendekostnad"),
			new Lookup().id(7).name("El 1"));

		final var result = ExpenseTypeMapper.resolveExpenseTypeId("RENT", proposal, null);

		assertThat(result).contains(42);
	}

	@Test
	void resolvesCaseInsensitively() {
		final var proposal = proposalWith(new Lookup().id(7).name("  el 1  "));

		final var result = ExpenseTypeMapper.resolveExpenseTypeId("ELECTRICITY", proposal, null);

		assertThat(result).contains(7);
	}

	@Test
	void returnsEmptyForUnmappedCostType() {
		final var proposal = proposalWith(new Lookup().id(42).name("Boendekostnad"));

		final var result = ExpenseTypeMapper.resolveExpenseTypeId("NONSENSE", proposal, null);

		assertThat(result).isEmpty();
	}

	@Test
	void returnsEmptyWhenMappedNameAbsentFromCatalogue() {
		final var proposal = proposalWith(new Lookup().id(7).name("El 1"));

		final var result = ExpenseTypeMapper.resolveExpenseTypeId("RENT", proposal, null);

		assertThat(result).isEmpty();
	}

	@Test
	void specialExpenseBucketResolvesAgainstSpecialCatalogue() {
		final var proposal = new CalculationProposal()
			.expenseTypes(List.of(new Lookup().id(7).name("El 1")))
			.specialExpenseTypes(List.of(new Lookup().id(88).name("Läkarvård")));

		assertThat(ExpenseTypeMapper.resolveExpenseTypeId("MEDICAL_CARE", proposal, BUCKET_SPECIAL_EXPENSE)).contains(88);
		assertThat(ExpenseTypeMapper.resolveExpenseTypeId("MEDICAL_CARE", proposal, null)).isEmpty();
	}
}
