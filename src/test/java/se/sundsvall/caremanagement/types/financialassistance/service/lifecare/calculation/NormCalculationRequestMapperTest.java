package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation;

import generated.se.sundsvall.lifecareintegrator.NormCalculationCatalogueEntry;
import generated.se.sundsvall.lifecareintegrator.NormCalculationExpenseRequest;
import generated.se.sundsvall.lifecareintegrator.NormCalculationIncomeRequest;
import generated.se.sundsvall.lifecareintegrator.NormCalculationMemberRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormExpenseRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormHeaderInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormIncomeRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormPersonRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningRowInput;

import static java.time.Month.SEPTEMBER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.CalculationFixtures.draft;

class NormCalculationRequestMapperTest {

	@Test
	void sendsTheDraftAsANewBeräkningNotYetFinal() {
		final var request = NormCalculationRequestMapper.toCreateRequest(draft(), "Riksnorm 2026", List.of());

		assertThat(request.getNormName()).isEqualTo("Riksnorm 2026");
		assertThat(request.getFromDate()).isEqualTo(LocalDate.of(2026, SEPTEMBER, 1));
		assertThat(request.getToDate()).isEqualTo(LocalDate.of(2026, SEPTEMBER, 30));
		assertThat(request.getCustomHouseholdSize()).isFalse();
		assertThat(request.getHouseholdSize()).isNull();
		assertThat(request.getFinalize()).isFalse();
		assertThat(request.getMembers()).extracting(NormCalculationMemberRequest::getPartyId, NormCalculationMemberRequest::getApplicant, NormCalculationMemberRequest::getIncluded,
			NormCalculationMemberRequest::getDays)
			.containsExactly(tuple("p1", true, true, null), tuple("p2", false, false, null));
		assertThat(request.getIncomes()).extracting(NormCalculationIncomeRequest::getTypeName, NormCalculationIncomeRequest::getAmountApplicant)
			.containsExactly(tuple("Efterlevandestöd", BigDecimal.valueOf(1500)));
		assertThat(request.getExpenses()).extracting(NormCalculationExpenseRequest::getTypeName, NormCalculationExpenseRequest::getAppliedAmount,
			NormCalculationExpenseRequest::getApprovedAmount, NormCalculationExpenseRequest::getNote)
			.containsExactly(tuple("Boendekostnad", BigDecimal.valueOf(6000), BigDecimal.valueOf(5500), null), tuple("A-kasseavgift", null, BigDecimal.valueOf(454), "jkljkl"));
		assertThat(request.getSpecialExpenses()).extracting(NormCalculationExpenseRequest::getTypeName).containsExactly("Tandvård");
	}

	@Test
	void namesAnIncomeTheCatalogueLacksByItsTypeId() {
		final var draft = draft();
		draft.getIncomes().getFirst().withTypeName("Efterlevandepension").withTypeId(7);
		final var incomeTypes = List.of(new NormCalculationCatalogueEntry().id(3).name("Lön efter skatt"), new NormCalculationCatalogueEntry().id(7).name("Efterlevandestöd"));

		final var request = NormCalculationRequestMapper.toCreateRequest(draft, null, incomeTypes);

		assertThat(request.getIncomes()).extracting(NormCalculationIncomeRequest::getTypeName).containsExactly("Efterlevandestöd");
	}

	@Test
	void sendsTheHouseholdsOwnSizeAndTheCaseworkersDays() {
		final var draft = draft().withHasCustomHouseholdSize(true).withHouseholdSize(3);
		draft.getPersons().getFirst().withCaseworkerDays(12);
		draft.getPersons().getLast().withCaseworkerDays(0);

		final var request = NormCalculationRequestMapper.toCreateRequest(draft, null, List.of());

		assertThat(request.getNormName()).isNull();
		assertThat(request.getCustomHouseholdSize()).isTrue();
		assertThat(request.getHouseholdSize()).isEqualTo(3);
		assertThat(request.getMembers()).extracting(NormCalculationMemberRequest::getDays).containsExactly(12, null);
	}

	@Test
	void leavesOutPersonsWithoutAPartyIdAndRemovedOrEmptyRows() {
		final var date = OffsetDateTime.parse("2026-09-02T23:30:00+02:00");
		final var draft = draft()
			.withPersons(List.of(NormPersonRow.create().withRole("APPLICANT").withIncluded(true).withPartyId("p1"), NormPersonRow.create().withIncluded(true),
				NormPersonRow.create().withPartyId("p3").withDeleted(true)))
			.withIncomes(List.of(
				NormIncomeRow.create().withTypeName("Lön").withCoapplicantEffectiveAmount(BigDecimal.TEN).withCoapplicantAmountDate(date).withApplicantAmountDate(date).withNote("n"),
				NormIncomeRow.create().withTypeName("Noll").withApplicantEffectiveAmount(BigDecimal.ZERO),
				NormIncomeRow.create().withTypeName("Bort").withApplicantEffectiveAmount(BigDecimal.ONE).withDeleted(true)))
			.withExpenses(List.of(
				NormExpenseRow.create().withBucket("SPECIAL_EXPENSE").withCostType("Glasögon").withEffectiveAmount(BigDecimal.ONE).withNote("note"),
				NormExpenseRow.create().withBucket("EXPENSE").withCostTypeDisplayName("Noll").withEffectiveAmount(BigDecimal.ZERO),
				NormExpenseRow.create().withBucket("EXPENSE").withCostTypeDisplayName("Utan"),
				NormExpenseRow.create().withBucket("EXPENSE").withCostTypeDisplayName("Bort").withEffectiveAmount(BigDecimal.ONE).withDeleted(true)))
			.withSpecialExpenses(null);

		final var request = NormCalculationRequestMapper.toCreateRequest(draft, null, List.of());

		assertThat(request.getMembers()).extracting(NormCalculationMemberRequest::getPartyId).containsExactly("p1");
		assertThat(request.getIncomes()).extracting(NormCalculationIncomeRequest::getTypeName, NormCalculationIncomeRequest::getAmountCoApplicant,
			NormCalculationIncomeRequest::getApplicantDate, NormCalculationIncomeRequest::getCoApplicantDate, NormCalculationIncomeRequest::getNote)
			.containsExactly(tuple("Lön", BigDecimal.TEN, LocalDate.of(2026, SEPTEMBER, 2), LocalDate.of(2026, SEPTEMBER, 2), "n"));
		assertThat(request.getExpenses()).isEmpty();
		assertThat(request.getSpecialExpenses()).extracting(NormCalculationExpenseRequest::getTypeName, NormCalculationExpenseRequest::getNote)
			.containsExactly(tuple("Glasögon", "note"));
	}

	@Test
	void sendsAnEmptyDraftWithoutRows() {
		final var request = NormCalculationRequestMapper.toCreateRequest(draft().withPersons(null).withIncomes(null).withExpenses(null).withSpecialExpenses(null), null, List.of());

		assertThat(request.getMembers()).isEmpty();
		assertThat(request.getIncomes()).isEmpty();
		assertThat(request.getExpenses()).isEmpty();
		assertThat(request.getSpecialExpenses()).isEmpty();
	}

	@Test
	void refusesADraftWithoutAPeriod() {
		assertThatThrownBy(() -> NormCalculationRequestMapper.toCreateRequest(draft().withCalculationFromDate(null), null, List.of()))
			.hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT)
			.hasMessageContaining("saknar period");
		assertThatThrownBy(() -> NormCalculationRequestMapper.toCreateRequest(draft().withCalculationToDate(null), null, List.of()))
			.hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT);
	}

	@Test
	void changesTheNormAndTheHouseholdSize() {
		final var change = NormCalculationRequestMapper.toHeaderChange(NormHeaderInput.create().withNormId(3).withHasCustomHouseholdSize(true).withHouseholdSize(4));

		assertThat(change.getHeader().getNormId()).isEqualTo(3);
		assertThat(change.getHeader().getCustomHouseholdSize()).isTrue();
		assertThat(change.getHeader().getHouseholdSize()).isEqualTo(4);
		assertThat(NormCalculationRequestMapper.toHeaderChange(NormHeaderInput.create().withHouseholdSize(2)).getHeader().getHouseholdSize()).isEqualTo(2);
		assertThat(NormCalculationRequestMapper.toHeaderChange(NormHeaderInput.create().withHasCustomHouseholdSize(false)).getHeader().getCustomHouseholdSize()).isFalse();
	}

	@Test
	void savesAgainOnAHeaderWithoutAChange() {
		final var change = NormCalculationRequestMapper.toHeaderChange(NormHeaderInput.create());

		assertThat(change.getHeader()).isNull();
		assertThat(change.getFinalize()).isNull();
	}

	@Test
	void refusesAPeriodChangeOrANormTypeFromDrakel() {
		assertThatThrownBy(() -> NormCalculationRequestMapper.toHeaderChange(NormHeaderInput.create().withNormType(List.of("NATIONAL_NORM"))))
			.hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT);
		assertThatThrownBy(() -> NormCalculationRequestMapper.toHeaderChange(NormHeaderInput.create().withCalculationFromDate(LocalDate.of(2026, SEPTEMBER, 1))))
			.hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT);
		assertThatThrownBy(() -> NormCalculationRequestMapper.toHeaderChange(NormHeaderInput.create().withCalculationToDate(LocalDate.of(2026, SEPTEMBER, 30))))
			.hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT)
			.hasMessageContaining("Perioden ändras i Lifecare");
	}

	@Test
	void addsChangesAndRemovesAnIncome() {
		final var input = NormberakningRowInput.create().withApplicantCaseworkerAmount(BigDecimal.TEN).withApplicantAmountDate("2026-09-02T00:00:00+02:00")
			.withCoapplicantCaseworkerAmount(BigDecimal.ONE).withCoapplicantAmountDate("2026-09-03").withNote("note");

		final var added = NormCalculationRequestMapper.toIncomeAddition("Lön efter skatt", input).getIncome();
		final var changed = NormCalculationRequestMapper.toIncomeChange("19", input).getIncome();
		final var removed = NormCalculationRequestMapper.toIncomeRemoval("19").getIncome();

		assertThat(added.getAction()).isEqualTo("add");
		assertThat(added.getTypeName()).isEqualTo("Lön efter skatt");
		assertThat(added.getRowId()).isNull();
		assertThat(added.getAmountApplicant()).isEqualTo(BigDecimal.TEN);
		assertThat(added.getApplicantDate()).isEqualTo(LocalDate.of(2026, SEPTEMBER, 2));
		assertThat(added.getAmountCoApplicant()).isEqualTo(BigDecimal.ONE);
		assertThat(added.getCoApplicantDate()).isEqualTo(LocalDate.of(2026, SEPTEMBER, 3));
		assertThat(added.getNote()).isEqualTo("note");
		assertThat(changed.getAction()).isEqualTo("change");
		assertThat(changed.getRowId()).isEqualTo("19");
		assertThat(changed.getAmountApplicant()).isEqualTo(BigDecimal.TEN);
		assertThat(removed.getAction()).isEqualTo("remove");
		assertThat(removed.getRowId()).isEqualTo("19");
		assertThat(removed.getAmountApplicant()).isNull();
		assertThat(NormCalculationRequestMapper.toIncomeChange("19", NormberakningRowInput.create().withApplicantAmountDate("")).getIncome().getApplicantDate()).isNull();
	}

	@Test
	void refusesADateItCannotRead() {
		final var input = NormberakningRowInput.create().withApplicantAmountDate("2 sep");

		assertThatThrownBy(() -> NormCalculationRequestMapper.toIncomeChange("19", input)).hasFieldOrPropertyWithValue("status", BAD_REQUEST);
	}

	@Test
	void addsAnUtgiftOrALevnadskostnadByItsCatalogueId() {
		final var expense = NormCalculationRequestMapper.toExpenseAddition(NormberakningRowInput.create().withCostType("3").withAppliedAmount(BigDecimal.TEN).withNote("n")).getExpense();
		final var special = NormCalculationRequestMapper.toExpenseAddition(NormberakningRowInput.create().withCostType("7").withBucket("SPECIAL_EXPENSE").withCaseworkerAmount(BigDecimal.ONE)
			.withAppliedAmount(BigDecimal.TEN)).getExpense();

		assertThat(expense.getAction()).isEqualTo("add");
		assertThat(expense.getSpecial()).isFalse();
		assertThat(expense.getTypeId()).isEqualTo(3);
		assertThat(expense.getAppliedAmount()).isEqualTo(BigDecimal.TEN);
		assertThat(expense.getApprovedAmount()).isEqualTo(BigDecimal.TEN);
		assertThat(expense.getNote()).isEqualTo("n");
		assertThat(special.getSpecial()).isTrue();
		assertThat(special.getTypeId()).isEqualTo(7);
		assertThat(special.getApprovedAmount()).isEqualTo(BigDecimal.ONE);
	}

	@Test
	void refusesAnExpenseTypeThatIsNoCatalogueId() {
		assertThatThrownBy(() -> NormCalculationRequestMapper.toExpenseAddition(NormberakningRowInput.create().withCostType("RENT")))
			.hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT)
			.hasMessageContaining("RENT");
		assertThatThrownBy(() -> NormCalculationRequestMapper.toExpenseAddition(NormberakningRowInput.create()))
			.hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT);
	}

	@Test
	void changesAndRemovesAnExpense() {
		final var changed = NormCalculationRequestMapper.toExpenseChange("E-3", NormberakningRowInput.create().withAppliedAmount(BigDecimal.TEN).withCaseworkerAmount(BigDecimal.ONE)
			.withNote("n")).getExpense();
		final var removed = NormCalculationRequestMapper.toExpenseRemoval("S-7").getExpense();

		assertThat(changed.getAction()).isEqualTo("change");
		assertThat(changed.getRowId()).isEqualTo("E-3");
		assertThat(changed.getAppliedAmount()).isEqualTo(BigDecimal.TEN);
		assertThat(changed.getApprovedAmount()).isEqualTo(BigDecimal.ONE);
		assertThat(changed.getNote()).isEqualTo("n");
		assertThat(removed.getAction()).isEqualTo("remove");
		assertThat(removed.getRowId()).isEqualTo("S-7");
	}

	@Test
	void changesAMembersDaysAndNormRow() {
		final var member = NormCalculationRequestMapper.toMemberChange("1", NormberakningRowInput.create().withCaseworkerDays(10).withNormRowId(2)).getMember();

		assertThat(member.getRowId()).isEqualTo("1");
		assertThat(member.getDays()).isEqualTo(10);
		assertThat(member.getNormRowId()).isEqualTo(2);
	}
}
