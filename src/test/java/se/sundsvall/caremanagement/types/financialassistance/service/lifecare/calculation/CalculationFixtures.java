package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation;

import generated.se.sundsvall.lifecareintegrator.NormCalculation;
import generated.se.sundsvall.lifecareintegrator.NormCalculationCatalogue;
import generated.se.sundsvall.lifecareintegrator.NormCalculationCatalogueEntry;
import generated.se.sundsvall.lifecareintegrator.NormCalculationExpense;
import generated.se.sundsvall.lifecareintegrator.NormCalculationIncome;
import generated.se.sundsvall.lifecareintegrator.NormCalculationMember;
import generated.se.sundsvall.lifecareintegrator.NormCalculationSummary;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CalculationDraft;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormExpenseRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormIncomeRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormPersonRow;

/** careM drafts and lifecare-integrator beräkningar the tests share. No real personal data. */
final class CalculationFixtures {

	private CalculationFixtures() {}

	static CalculationDraft draft() {
		return CalculationDraft.create()
			.withNormId(1)
			.withCalculationFromDate(LocalDate.of(2026, Month.SEPTEMBER, 1))
			.withCalculationToDate(LocalDate.of(2026, Month.SEPTEMBER, 30))
			.withHasCustomHouseholdSize(false)
			.withPersons(new ArrayList<>(List.of(
				NormPersonRow.create().withRole("APPLICANT").withName("Test Testsson").withIncluded(true).withPartyId("p1"),
				NormPersonRow.create().withRole("CHILD").withName("Testar").withIncluded(false).withPartyId("p2"))))
			.withIncomes(new ArrayList<>(List.of(NormIncomeRow.create().withTypeId(27).withTypeName("Efterlevandestöd").withApplicantEffectiveAmount(BigDecimal.valueOf(1500)))))
			.withExpenses(new ArrayList<>(List.of(
				NormExpenseRow.create().withBucket("EXPENSE").withCostTypeDisplayName("Boendekostnad").withAppliedAmount(BigDecimal.valueOf(6000)).withEffectiveAmount(BigDecimal.valueOf(5500)),
				NormExpenseRow.create().withBucket("EXPENSE").withCostTypeDisplayName("A-kasseavgift").withEffectiveAmount(BigDecimal.valueOf(454)).withSpecification("jkljkl"))))
			.withSpecialExpenses(new ArrayList<>(List.of(
				NormExpenseRow.create().withBucket("SPECIAL_EXPENSE").withCostTypeDisplayName("Tandvård").withEffectiveAmount(BigDecimal.valueOf(300)))));
	}

	static NormCalculationCatalogue catalogue() {
		return new NormCalculationCatalogue()
			.norms(List.of(entry(1, "Riksnorm 2026"), entry(3, "Nettonorm 2026")))
			.normRows(List.of(entry(2, "Ensamstående 3940.00")))
			.incomeTypes(List.of(entry(1, "Lön efter skatt"), entry(19, "Aktivitetsstöd")))
			.expenseTypes(List.of(entry(3, "Boendekostnad")))
			.specialExpenseTypes(List.of(entry(7, "Tandvård")));
	}

	static NormCalculationCatalogueEntry entry(final int id, final String name) {
		return new NormCalculationCatalogueEntry().id(id).name(name);
	}

	/** Beräkning 30: Lön efter skatt 5 000 gross, counted 3 750 with jobbstimulans. */
	static NormCalculation savedCalculation() {
		return new NormCalculation()
			.calculationId(30)
			.serviceId(24)
			.normId(1)
			.normName("Riksnorm 2026")
			.date(LocalDate.of(2026, Month.SEPTEMBER, 24))
			.startDate(LocalDate.of(2026, Month.SEPTEMBER, 1))
			.endDate(LocalDate.of(2026, Month.SEPTEMBER, 30))
			.finalized(false)
			.updated("2026-09-24 10:00")
			.customHouseholdSize(false)
			.householdSize(2)
			.applicantJobStimulus(true)
			.coApplicantJobStimulus(false)
			.amountForHouseholdSize(BigDecimal.valueOf(1280))
			.commonHouseholdCost(BigDecimal.valueOf(1280))
			.incomeSum(BigDecimal.valueOf(3750))
			.expenseSum(BigDecimal.valueOf(5000))
			.specialExpenseSum(BigDecimal.valueOf(300))
			.summary(new NormCalculationSummary().income(BigDecimal.valueOf(3750)).norm(BigDecimal.valueOf(3940)).expenses(BigDecimal.valueOf(5000)).result(BigDecimal.valueOf(-1190)))
			.members(new ArrayList<>(List.of(
				new NormCalculationMember().rowId("1").partyId("p1").name("Testsson, Test").role("applicant").included(true).normRowId(2).normRowName("Ensamstående")
					.amount(BigDecimal.valueOf(3940)),
				new NormCalculationMember().rowId("2").name("Testsson, Barn").role("child").included(false).days(10)
					.deviationFromDate(LocalDate.of(2026, Month.SEPTEMBER, 5)).deviationToDate(LocalDate.of(2026, Month.SEPTEMBER, 14)))))
			.incomes(new ArrayList<>(List.of(new NormCalculationIncome().rowId("1").typeId(1).typeName("Lön efter skatt")
				.amountApplicant(BigDecimal.valueOf(5000)).countedApplicant(BigDecimal.valueOf(3750)).applicantJobStimulus(true)
				.amountCoApplicant(BigDecimal.valueOf(200)).countedCoApplicant(BigDecimal.valueOf(150)).coApplicantJobStimulus(true)
				.applicantDate(LocalDate.of(2026, Month.SEPTEMBER, 2)).note("SSBTEK"))))
			.expenses(new ArrayList<>(List.of(new NormCalculationExpense().rowId("E-3").typeId(3).typeName("Boendekostnad")
				.appliedAmount(BigDecimal.valueOf(5500)).approvedAmount(BigDecimal.valueOf(5000)).note("hyra"))))
			.specialExpenses(new ArrayList<>(List.of(new NormCalculationExpense().rowId("S-7").typeId(7).typeName("Tandvård").approvedAmount(BigDecimal.valueOf(300)))))
			.catalogue(catalogue());
	}
}
