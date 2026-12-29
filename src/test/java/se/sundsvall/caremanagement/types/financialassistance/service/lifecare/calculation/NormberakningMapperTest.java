package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation;

import generated.se.sundsvall.lifecareintegrator.Calculation;
import generated.se.sundsvall.lifecareintegrator.CalculationExpense;
import generated.se.sundsvall.lifecareintegrator.CalculationIncome;
import generated.se.sundsvall.lifecareintegrator.CalculationPerson;
import generated.se.sundsvall.lifecareintegrator.NormCalculation;
import generated.se.sundsvall.lifecareintegrator.NormCalculationMember;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CalculationDraft;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormExpenseRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormIncomeRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormPersonRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.TypeOption;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningExpenseRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningNormRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningPersonRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningPreviousPerson;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningRowInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningTypeOption;

import static java.time.Month.SEPTEMBER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.CalculationFixtures.catalogue;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.CalculationFixtures.savedCalculation;

class NormberakningMapperTest {

	@Test
	void showsLifecaresBeräkningsHeaderInTheTabsDraftShape() {
		final var view = NormberakningMapper.toLifecareDraftView(savedCalculation(), "2026-09", Map.of());

		assertThat(view.getSource()).isEqualTo("LIFECARE");
		assertThat(view.getApplicationMonth()).isEqualTo("2026-09");
		assertThat(view.getNormId()).isEqualTo(1);
		assertThat(view.getNormTypeDisplayNames()).containsExactly("Riksnorm 2026");
		assertThat(view.getCalculationFromDate()).isEqualTo("2026-09-01");
		assertThat(view.getCalculationToDate()).isEqualTo("2026-09-30");
		assertThat(view.getCalculationDate()).isEqualTo("2026-09-24");
		assertThat(view.getHasCustomHouseholdSize()).isFalse();
		assertThat(view.getHouseholdSize()).isEqualTo(2);
		assertThat(view.getApplicantJobStimulus()).isTrue();
		assertThat(view.getCoapplicantJobStimulus()).isFalse();
		assertThat(view.getAmountForHouseholdSize()).isEqualByComparingTo("1280");
		assertThat(view.getCommonHouseholdCost()).isEqualByComparingTo("1280");
		assertThat(view.getFamilyMembers()).isEqualTo(1);
		assertThat(view.getIncomeSum()).isEqualByComparingTo("3750");
		assertThat(view.getExpenseSum()).isEqualByComparingTo("5000");
		assertThat(view.getSpecialExpenseSum()).isEqualByComparingTo("300");
		assertThat(view.getUpdated()).isEqualTo("2026-09-24 10:00");
		assertThat(view.getFinalized()).isFalse();
		assertThat(view.getNormRows()).extracting(NormberakningNormRow::getId, NormberakningNormRow::getName).containsExactly(tuple(2, "Ensamstående 3940.00"));
	}

	@Test
	void showsLifecaresBeräkningsPersonsWithTheirRoleAndPersonnummer() {
		final var view = NormberakningMapper.toLifecareDraftView(savedCalculation(), null, Map.of("p1", "19880209T050"));

		assertThat(view.getPersons())
			.extracting(NormberakningPersonRow::getId, NormberakningPersonRow::getRole, NormberakningPersonRow::getPosition, NormberakningPersonRow::getPartyId,
				NormberakningPersonRow::getPersonalNumber, NormberakningPersonRow::getIncluded, NormberakningPersonRow::getCaseworkerDays, NormberakningPersonRow::getNormRowId,
				NormberakningPersonRow::getNormInterval, NormberakningPersonRow::getDeviationFromDate)
			.containsExactly(
				tuple("1", "APPLICANT", 0, "p1", "19880209T050", true, null, 2, "Ensamstående", null),
				tuple("2", "CHILD", 1, null, null, false, 10, null, null, "2026-09-05"));
		assertThat(view.getPersons().getFirst().getAmount()).isEqualByComparingTo("3940");
		assertThat(view.getPersons()).allSatisfy(person -> assertThat(person.getOrigin()).isEqualTo("CASEWORKER"));
	}

	@Test
	void namesEachRoleLifecareIntegratorGivesAsCaremsDraftDoes() {
		final var calculation = new NormCalculation().members(List.of(
			new NormCalculationMember().role("coApplicant"), new NormCalculationMember().role("visitationChild"), new NormCalculationMember().role("other"), new NormCalculationMember()));

		assertThat(NormberakningMapper.toLifecareDraftView(calculation, null, Map.of()).getPersons())
			.extracting(NormberakningPersonRow::getRole)
			.containsExactly("CO_APPLICANT", "VISITATION_CHILD", null, null);
	}

	@Test
	void showsTheGrossEnteredAndTheAmountCountedWithJobbstimulans() {
		final var income = NormberakningMapper.toLifecareDraftView(savedCalculation(), null, Map.of()).getIncomes().getFirst();

		assertThat(income.getId()).isEqualTo("1");
		assertThat(income.getTypeId()).isEqualTo(1);
		assertThat(income.getTypeName()).isEqualTo("Lön efter skatt");
		assertThat(income.getApplicantCaseworkerAmount()).isEqualByComparingTo("5000");
		assertThat(income.getApplicantEffectiveAmount()).isEqualByComparingTo("5000");
		assertThat(income.getApplicantJobStimulus()).isTrue();
		assertThat(income.getApplicantCountedAmount()).isEqualByComparingTo("3750");
		assertThat(income.getApplicantAmountDate()).isEqualTo("2026-09-02");
		assertThat(income.getCoapplicantCaseworkerAmount()).isEqualByComparingTo("200");
		assertThat(income.getCoapplicantJobStimulus()).isTrue();
		assertThat(income.getCoapplicantCountedAmount()).isEqualByComparingTo("150");
		assertThat(income.getCoapplicantAmountDate()).isNull();
		assertThat(income.getNote()).isEqualTo("SSBTEK");
	}

	@Test
	void leavesTheCountedAmountOutWithoutJobbstimulans() {
		final var calculation = savedCalculation();
		calculation.getIncomes().getFirst().applicantJobStimulus(false).coApplicantJobStimulus(null);

		final var income = NormberakningMapper.toLifecareDraftView(calculation, null, Map.of()).getIncomes().getFirst();

		assertThat(income.getApplicantJobStimulus()).isNull();
		assertThat(income.getApplicantCountedAmount()).isNull();
		assertThat(income.getCoapplicantJobStimulus()).isNull();
		assertThat(income.getCoapplicantCountedAmount()).isNull();
	}

	@Test
	void showsLifecaresUtgifterAndLevnadskostnaderInTheirBuckets() {
		final var view = NormberakningMapper.toLifecareDraftView(savedCalculation(), null, Map.of());

		assertThat(view.getExpenses())
			.extracting(NormberakningExpenseRow::getId, NormberakningExpenseRow::getBucket, NormberakningExpenseRow::getCostType, NormberakningExpenseRow::getCostTypeDisplayName,
				NormberakningExpenseRow::getNote)
			.containsExactly(tuple("E-3", "EXPENSE", "3", "Boendekostnad", "hyra"));
		assertThat(view.getExpenses().getFirst().getAppliedAmount()).isEqualByComparingTo("5500");
		assertThat(view.getExpenses().getFirst().getCaseworkerAmount()).isEqualByComparingTo("5000");
		assertThat(view.getExpenses().getFirst().getEffectiveAmount()).isEqualByComparingTo("5000");
		assertThat(view.getSpecialExpenses()).extracting(NormberakningExpenseRow::getId, NormberakningExpenseRow::getBucket, NormberakningExpenseRow::getPosition)
			.containsExactly(tuple("S-7", "SPECIAL_EXPENSE", 0));
	}

	@Test
	void showsABeräkningWithoutRowsOrCatalogue() {
		final var view = NormberakningMapper.toLifecareDraftView(new NormCalculation().normName(""), null, Map.of());

		assertThat(view.getNormTypeDisplayNames()).isEmpty();
		assertThat(view.getPersons()).isEmpty();
		assertThat(view.getIncomes()).isEmpty();
		assertThat(view.getNormRows()).isEmpty();
		assertThat(view.getFamilyMembers()).isZero();
		assertThat(view.getCalculationFromDate()).isNull();
		assertThat(view.getFinalized()).isFalse();
	}

	@Test
	void showsLifecaresSummeringAsLifecareIntegratorGivesIt() {
		final var view = NormberakningMapper.toLifecareCalculationView(savedCalculation());

		assertThat(view.getId()).isEqualTo(30);
		assertThat(view.getNormName()).isEqualTo("Riksnorm 2026");
		assertThat(view.getDate()).isEqualTo("2026-09-24");
		assertThat(view.getStartDate()).isEqualTo("2026-09-01");
		assertThat(view.getEndDate()).isEqualTo("2026-09-30");
		assertThat(view.getFinalized()).isFalse();
		assertThat(view.getUpdated()).isEqualTo("2026-09-24 10:00");
		assertThat(view.getSummary().getIncome()).isEqualByComparingTo("3750");
		assertThat(view.getSummary().getNorm()).isEqualByComparingTo("3940");
		assertThat(view.getSummary().getExpenses()).isEqualByComparingTo("5000");
		assertThat(view.getSummary().getResult()).isEqualByComparingTo("-1190");
		assertThat(NormberakningMapper.toLifecareCalculationView(new NormCalculation()).getSummary()).isNull();
	}

	@Test
	void showsThePreviousBeräkningAsLifecareCountedIt() {
		final var previous = new Calculation()
			.id(12)
			.norm("Riksnorm 2026")
			.fromDate(LocalDate.of(2026, 8, 1))
			.toDate(LocalDate.of(2026, 8, 31))
			.incomeSum(BigDecimal.valueOf(5600))
			.expenseSum(BigDecimal.valueOf(5000))
			.specialExpenseSum(BigDecimal.ZERO)
			.normSum(BigDecimal.valueOf(3940))
			.commonHouseholdCost(BigDecimal.valueOf(1280))
			.familyCost(BigDecimal.valueOf(3940))
			.balance(BigDecimal.valueOf(-4620))
			.totalSum(BigDecimal.valueOf(10220))
			.finalCalculation(true)
			.persons(List.of(new CalculationPerson().partyId("p1").name("Testsson, Test").amount(BigDecimal.valueOf(3940)).deviationFromDate(LocalDate.of(2026, 8, 5))))
			.incomes(List.of(new CalculationIncome().type("Aktivitetsstöd").amountApplicant(BigDecimal.valueOf(5600)).applicantSearchDate(LocalDate.of(2026, 6, 17))
				.amountCoApplicant(BigDecimal.ZERO)))
			.expenses(List.of(new CalculationExpense().type("Boendekostnad").appliedAmount(BigDecimal.valueOf(5000)).approvedAmount(BigDecimal.valueOf(5000))))
			.specialExpenses(List.of(new CalculationExpense().type("Tandvård").approvedAmount(BigDecimal.ONE)));

		final var view = NormberakningMapper.toPreviousCalculation(previous);

		assertThat(view.getId()).isEqualTo(12);
		assertThat(view.getNorm()).isEqualTo("Riksnorm 2026");
		assertThat(view.getFromDate()).isEqualTo("2026-08-01");
		assertThat(view.getToDate()).isEqualTo("2026-08-31");
		assertThat(view.getIncomeSum()).isEqualByComparingTo("5600");
		assertThat(view.getExpenseSum()).isEqualByComparingTo("5000");
		assertThat(view.getSpecialExpenseSum()).isEqualByComparingTo("0");
		assertThat(view.getNormSum()).isEqualByComparingTo("3940");
		assertThat(view.getCommonHouseholdCost()).isEqualByComparingTo("1280");
		assertThat(view.getFamilyCost()).isEqualByComparingTo("3940");
		assertThat(view.getBalance()).isEqualByComparingTo("-4620");
		assertThat(view.getTotalSum()).isEqualByComparingTo("10220");
		assertThat(view.getIsFinal()).isTrue();
		assertThat(view.getPersons()).extracting(NormberakningPreviousPerson::getName, NormberakningPreviousPerson::getDeviationFromDate, NormberakningPreviousPerson::getDeviationToDate)
			.containsExactly(tuple("Testsson, Test", "2026-08-05", null));
		assertThat(view.getIncomes().getFirst().getType()).isEqualTo("Aktivitetsstöd");
		assertThat(view.getIncomes().getFirst().getApplicantSearchDate()).isEqualTo("2026-06-17");
		assertThat(view.getIncomes().getFirst().getCoApplicantSearchDate()).isNull();
		assertThat(view.getExpenses().getFirst().getApprovedAmount()).isEqualByComparingTo("5000");
		assertThat(view.getSpecialExpenses().getFirst().getType()).isEqualTo("Tandvård");
		assertThat(NormberakningMapper.toPreviousCalculation(new Calculation()).getIsFinal()).isFalse();
	}

	@Test
	void offersLifecaresCatalogueAsTypeOptions() {
		final var types = NormberakningMapper.toTypes(catalogue());

		assertThat(types.getNorms()).extracting(NormberakningTypeOption::getCode, NormberakningTypeOption::getDisplayName)
			.containsExactly(tuple("1", "Riksnorm 2026"), tuple("3", "Nettonorm 2026"));
		assertThat(types.getIncomeTypes()).extracting(NormberakningTypeOption::getCode).containsExactly("1", "19");
		assertThat(types.getCostTypes()).extracting(NormberakningTypeOption::getDisplayName).containsExactly("Boendekostnad");
		assertThat(types.getLivingCostTypes()).extracting(NormberakningTypeOption::getDisplayName).containsExactly("Tandvård");
		assertThat(NormberakningMapper.toTypeOptions(null)).isEmpty();
	}

	@Test
	void showsCaremsDraftWithEachPersonsPersonnummer() {
		final var created = OffsetDateTime.of(2026, 9, 1, 0, 0, 0, 0, ZoneOffset.UTC);
		final var draft = CalculationDraft.create()
			.withErrandId("e1")
			.withApplicationMonth("2026-09")
			.withNormId(1)
			.withNormType(List.of("NATIONAL_NORM"))
			.withNormTypeDisplayNames(List.of("Riksnorm"))
			.withCalculationFromDate(LocalDate.of(2026, SEPTEMBER, 1))
			.withCalculationToDate(LocalDate.of(2026, SEPTEMBER, 30))
			.withCalculationDate(LocalDate.of(2026, SEPTEMBER, 24))
			.withHasCustomHouseholdSize(true)
			.withHouseholdSize(3)
			.withPersons(List.of(NormPersonRow.create().withId("r1").withPartyId("p1").withRole("APPLICANT").withIncluded(true)
				.withDeviationFromDate(LocalDate.of(2026, SEPTEMBER, 5)), NormPersonRow.create().withId("r2")))
			.withIncomes(List.of(NormIncomeRow.create().withId("i1").withApplicantAmountDate(created).withApplicantEffectiveAmount(BigDecimal.TEN)))
			.withExpenses(List.of(NormExpenseRow.create().withId("x1").withBucket("EXPENSE").withCostType("RENT").withProcessAmount(BigDecimal.ONE)))
			.withSpecialExpenses(null)
			.withIncomeSum(BigDecimal.TEN)
			.withCreated(created)
			.withUpdated(created);

		final var view = NormberakningMapper.toCaremDraftView(draft, Map.of("p1", "19880209T050"));

		assertThat(view.getSource()).isEqualTo("CAREM");
		assertThat(view.getErrandId()).isEqualTo("e1");
		assertThat(view.getCalculationFromDate()).isEqualTo("2026-09-01");
		assertThat(view.getCalculationDate()).isEqualTo("2026-09-24");
		assertThat(view.getCreated()).isEqualTo("2026-09-01T00:00:00Z");
		assertThat(view.getHouseholdSize()).isEqualTo(3);
		assertThat(view.getNormType()).containsExactly("NATIONAL_NORM");
		assertThat(view.getPersons()).extracting(NormberakningPersonRow::getId, NormberakningPersonRow::getPersonalNumber, NormberakningPersonRow::getDeviationFromDate)
			.containsExactly(tuple("r1", "19880209T050", "2026-09-05"), tuple("r2", null, null));
		assertThat(view.getIncomes().getFirst().getApplicantAmountDate()).isEqualTo("2026-09-01T00:00:00Z");
		assertThat(view.getExpenses().getFirst().getProcessAmount()).isEqualByComparingTo("1");
		assertThat(view.getSpecialExpenses()).isEmpty();
		assertThat(view.getFinalized()).isNull();
	}

	@Test
	void offersCaremsTypesWithTheLifecareLabelFirst() {
		assertThat(NormberakningMapper.toTypeOption(TypeOption.create().withCode("RENT").withInternalDisplayName("Boendekostnad").withExternalDisplayName("Hyra")).getDisplayName())
			.isEqualTo("Boendekostnad");
		assertThat(NormberakningMapper.toTypeOption(TypeOption.create().withCode("RENT").withExternalDisplayName("Hyra")).getDisplayName()).isEqualTo("Hyra");
		assertThat(NormberakningMapper.toTypeOption(TypeOption.create().withCode("RENT")).getDisplayName()).isEqualTo("RENT");
	}

	@Test
	void mapsARowInputToCaremsSectionInputs() {
		final var input = NormberakningRowInput.create()
			.withTypeId(19).withTypeName("Aktivitetsstöd").withApplicantCaseworkerAmount(BigDecimal.TEN).withApplicantAmountDate("2026-09-02T00:00:00+02:00")
			.withCoapplicantCaseworkerAmount(BigDecimal.ONE).withCoapplicantAmountDate("2026-09-03T00:00:00Z")
			.withCostType("RENT").withBucket("EXPENSE").withOtherSubType("x").withSpecification("spec").withAppliedAmount(BigDecimal.TWO).withCaseworkerAmount(BigDecimal.ONE)
			.withPartyId("p1").withRole("CHILD").withName("Barn").withCaseworkerDays(5).withIncluded(true).withDeviationFromDate("2026-09-01").withDeviationToDate("2026-09-10")
			.withNormInterval("Barn 7-10").withNote("note");

		final var income = NormberakningMapper.toIncomeInput(input);
		final var expense = NormberakningMapper.toExpenseInput(input);
		final var person = NormberakningMapper.toPersonInput(input);

		assertThat(income.getApplicantAmountDate()).isEqualTo(OffsetDateTime.parse("2026-09-02T00:00:00+02:00"));
		assertThat(income.getCoapplicantAmountDate()).isEqualTo(OffsetDateTime.parse("2026-09-03T00:00:00Z"));
		assertThat(income.getTypeName()).isEqualTo("Aktivitetsstöd");
		assertThat(income.getNote()).isEqualTo("note");
		assertThat(expense.getCostType()).isEqualTo("RENT");
		assertThat(expense.getAppliedAmount()).isEqualTo(BigDecimal.TWO);
		assertThat(expense.getSpecification()).isEqualTo("spec");
		assertThat(person.getDeviationFromDate()).isEqualTo(LocalDate.of(2026, SEPTEMBER, 1));
		assertThat(person.getDeviationToDate()).isEqualTo(LocalDate.of(2026, SEPTEMBER, 10));
		assertThat(person.getIncluded()).isTrue();
		assertThat(person.getNormInterval()).isEqualTo("Barn 7-10");
		assertThat(NormberakningMapper.toIncomeInput(NormberakningRowInput.create()).getApplicantAmountDate()).isNull();
		assertThat(NormberakningMapper.toPersonInput(NormberakningRowInput.create()).getDeviationFromDate()).isNull();
	}

	@Test
	void readsAPlainAttributionDateAsTheStartOfThatDayInSweden() {
		// The API documents "ISO date or date-time" and the Lifecare path takes both; the draft path now does too.
		final var income = NormberakningMapper.toIncomeInput(NormberakningRowInput.create().withApplicantAmountDate("2026-09-02"));

		assertThat(income.getApplicantAmountDate()).isEqualTo(OffsetDateTime.parse("2026-09-02T00:00:00+02:00"));
	}

	@Test
	void refusesDatesCaremsDraftCannotRead() {
		assertThatThrownBy(() -> NormberakningMapper.toIncomeInput(NormberakningRowInput.create().withApplicantAmountDate("2 september")))
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST);
		assertThatThrownBy(() -> NormberakningMapper.toPersonInput(NormberakningRowInput.create().withDeviationFromDate("2026-09-02T00:00:00Z")))
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST);
	}

}
