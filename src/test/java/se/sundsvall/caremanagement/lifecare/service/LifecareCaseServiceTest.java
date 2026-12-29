package se.sundsvall.caremanagement.lifecare.service;

import generated.se.sundsvall.lifecareintegrator.Actualisation;
import generated.se.sundsvall.lifecareintegrator.Calculation;
import generated.se.sundsvall.lifecareintegrator.CalculationExpense;
import generated.se.sundsvall.lifecareintegrator.CalculationIncome;
import generated.se.sundsvall.lifecareintegrator.CalculationPerson;
import generated.se.sundsvall.lifecareintegrator.Decision;
import generated.se.sundsvall.lifecareintegrator.FamilyCareDecisionDetails;
import generated.se.sundsvall.lifecareintegrator.Person;
import generated.se.sundsvall.lifecareintegrator.RelatedPerson;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.lifecare.service.model.PreviousFamily;

import static java.time.Month.JUNE;
import static java.time.Month.MARCH;
import static java.time.Month.MAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LifecareCaseServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String ERRAND_ID = "b82bd8ac-1507-4d9a-958d-369261eecc15";

	private static final LocalDate REFERENCE = LocalDate.of(2026, JUNE, 15);

	private static final String APPLICANT_PARTY_ID = "3f5ca9a0-1c2d-4e3f-8a9b-0c1d2e3f4a5b";
	private static final String CO_APPLICANT_PARTY_ID = "7b6a5c4d-3e2f-4a1b-9c8d-7e6f5a4b3c2d";
	private static final String CHILD_PARTY_ID = "1a2b3c4d-5e6f-4a7b-8c9d-0e1f2a3b4c5d";
	private static final String FORMER_MEMBER_PARTY_ID = "9e8d7c6b-5a4f-4e3d-8c2b-1a0f9e8d7c6b";

	@Mock
	private LifecareIntegratorIntegration integrationMock;

	private LifecareCaseService service() {
		return new LifecareCaseService(integrationMock, 13, List.of("Aktuell"));
	}

	private void noActualisations() {
		when(integrationMock.getActualisations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of());
	}

	private void noCalculations() {
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of());
	}

	@Test
	void footprintFromDecisionsWithMonthRangeAndCoApplicant() {
		final var decision = new Decision()
			.validFrom(LocalDate.parse("2026-05-01"))
			.validTo(LocalDate.parse("2026-06-30"))
			.familyCareDetails(new FamilyCareDecisionDetails()
				.addPersonsItem(new RelatedPerson().partyId(CO_APPLICANT_PARTY_ID).coApplicant(true)));

		noActualisations();
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(decision));
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(new Calculation()));

		final var summary = service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(summary.hasFootprint()).isTrue();
		assertThat(summary.decisionMonths()).containsExactlyInAnyOrder(YearMonth.of(2026, MAY), YearMonth.of(2026, JUNE));
		assertThat(summary.latestDecisionPeriod()).isEqualTo(YearMonth.of(2026, JUNE));
		assertThat(summary.hasCalculation()).isTrue();
		assertThat(summary.hasCoApplicant()).isTrue();
	}

	@Test
	void footprintFromActualisationOnly() {
		when(integrationMock.getActualisations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(
				new Actualisation().status("Aktuell")));
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of());
		noCalculations();

		final var summary = service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(summary.hasFootprint()).isTrue();
		assertThat(summary.hasOpenCase()).isTrue();
		assertThat(summary.decisionMonths()).isEmpty();
		assertThat(summary.latestDecisionPeriod()).isNull();
		assertThat(summary.hasCoApplicant()).isFalse();
	}

	@Test
	void openCaseStatusMatchIsCaseAndWhitespaceInsensitive() {
		when(integrationMock.getActualisations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(
				new Actualisation().status("  aKtUeLl ")));
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of());
		noCalculations();

		assertThat(service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE).hasOpenCase()).isTrue();
	}

	@Test
	void aStatusOutsideTheOpenVocabularyIsNotAnOpenCase() {
		when(integrationMock.getActualisations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(
				new Actualisation().status("Avslutad")));
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of());
		noCalculations();

		final var summary = service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(summary.hasFootprint()).isTrue();
		assertThat(summary.hasOpenCase()).isFalse();
	}

	@Test
	void anActualisationWithoutAReadableStatusLeavesTheOpenCaseUnknown() {
		// FamilyCare's status vocabulary is not fully confirmed — an unreadable status must report "unknown", not "closed".
		when(integrationMock.getActualisations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(
				new Actualisation().status(" ")));
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of());
		noCalculations();

		final var summary = service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(summary.hasFootprint()).isTrue();
		assertThat(summary.hasOpenCase()).isNull();
	}

	@Test
	void blankConfiguredStatusesAreIgnored() {
		when(integrationMock.getActualisations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(
				new Actualisation().status("Aktuell")));
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of());
		noCalculations();

		final var service = new LifecareCaseService(integrationMock, 13, List.of(" ", "Aktuell"));

		assertThat(service.summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE).hasOpenCase()).isTrue();
	}

	@Test
	void footprintFromCalculationOnly() {
		noActualisations();
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of());
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(new Calculation()));

		final var summary = service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(summary.hasFootprint()).isTrue();
		assertThat(summary.hasCalculation()).isTrue();
	}

	@Test
	void noFootprintYieldsEmptySummary() {
		noActualisations();
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of());
		noCalculations();

		final var summary = service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(summary.hasFootprint()).isFalse();
		assertThat(summary.decisionMonths()).isEmpty();
		assertThat(summary.latestDecisionPeriod()).isNull();
		assertThat(summary.hasCalculation()).isFalse();
		assertThat(summary.hasCoApplicant()).isFalse();
	}

	@Test
	void decisionMonthsFromSingleDateAndCoApplicantScalar() {
		noActualisations();
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(
				new Decision().validTo(LocalDate.parse("2026-06-30")).familyCareDetails(new FamilyCareDecisionDetails().coApplicant("Bo Berg"))));
		noCalculations();

		final var summary = service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(summary.decisionMonths()).containsExactly(YearMonth.of(2026, JUNE));
		assertThat(summary.hasCoApplicant()).isTrue();
	}

	@Test
	void latestDecisionDrivesPeriodAndConstellation() {
		final var older = new Decision().validTo(LocalDate.parse("2026-03-31")).familyCareDetails(new FamilyCareDecisionDetails().coApplicant("Karl Karlsson"));
		final var newer = new Decision().validTo(LocalDate.parse("2026-05-31")); // no co-applicant
		noActualisations();
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(older, newer));
		noCalculations();

		final var summary = service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(summary.latestDecisionPeriod()).isEqualTo(YearMonth.of(2026, MAY));
		assertThat(summary.hasCoApplicant()).isFalse(); // newest decision has none
		assertThat(summary.decisionMonths()).containsExactlyInAnyOrder(YearMonth.of(2026, MARCH), YearMonth.of(2026, MAY));
	}

	@Test
	void latestRosterReadsLatestCalculationMembersAndFlaggedCoApplicant() {
		final var olderCalc = new Calculation().toDate(LocalDate.parse("2026-04-30"))
			.addPersonsItem(new CalculationPerson().partyId(FORMER_MEMBER_PARTY_ID).name("Old"));
		final var newerCalc = new Calculation().toDate(LocalDate.parse("2026-06-30"))
			.addPersonsItem(new CalculationPerson().partyId(APPLICANT_PARTY_ID).name("Anna"))
			.addPersonsItem(new CalculationPerson().partyId(CHILD_PARTY_ID).name("Kid"));
		final var decision = new Decision().validTo(LocalDate.parse("2026-06-30"))
			.familyCareDetails(new FamilyCareDecisionDetails().addPersonsItem(new RelatedPerson().partyId(CO_APPLICANT_PARTY_ID).coApplicant(true)));

		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(olderCalc, newerCalc));
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(decision));

		final var roster = service().latestRoster(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(roster.applicant()).isEqualTo(APPLICANT_PARTY_ID);
		assertThat(roster.coApplicant()).isEqualTo(CO_APPLICANT_PARTY_ID);
		assertThat(roster.members()).extracting(LifecareRoster.Member::partyId).containsExactly(APPLICANT_PARTY_ID, CHILD_PARTY_ID);
		assertThat(roster.members()).extracting(LifecareRoster.Member::name).containsExactly("Anna", "Kid");
	}

	@Test
	void latestRosterKeepsAPersonWithoutAPartyIdByNameAndFallsBackToScalarCoApplicant() {
		final var calc = new Calculation().toDate(LocalDate.parse("2026-06-30"))
			.addPersonsItem(new CalculationPerson().partyId(APPLICANT_PARTY_ID).name("Anna"))
			.addPersonsItem(new CalculationPerson().partyId(null).name("Kid"));

		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(calc));
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(
				new Decision().validTo(LocalDate.parse("2026-06-30")).familyCareDetails(new FamilyCareDecisionDetails().coApplicant("Bo Berg"))));

		final var roster = service().latestRoster(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(roster.members()).containsExactly(
			new LifecareRoster.Member(APPLICANT_PARTY_ID, "Anna"),
			new LifecareRoster.Member(null, "Kid"));
		// FamilyCare's own co-applicant field is free text, not an identity, so it is passed through as it came.
		assertThat(roster.coApplicant()).isEqualTo("Bo Berg");
	}

	@Test
	void latestRosterEmptyWhenNoCalculationsOrDecisions() {
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of());
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of());

		final var roster = service().latestRoster(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(roster.applicant()).isEqualTo(APPLICANT_PARTY_ID);
		assertThat(roster.coApplicant()).isNull();
		assertThat(roster.members()).isEmpty();
	}

	@Test
	void previousCalculationIncomeTypesFromLatestCalcBeforeApplicationMonth() {
		final var older = new Calculation().toDate(LocalDate.parse("2026-03-31"))
			.addIncomesItem(new CalculationIncome().type("Aktivitetsstöd"));
		final var previous = new Calculation().toDate(LocalDate.parse("2026-05-31"))
			.addIncomesItem(new CalculationIncome().type("Bostadsbidrag"))
			.addIncomesItem(new CalculationIncome().type("Dagersättning"))
			.addIncomesItem(new CalculationIncome().type("Bostadsbidrag")); // duplicate collapses
		final var thisMonth = new Calculation().toDate(LocalDate.parse("2026-06-30"))
			.addIncomesItem(new CalculationIncome().type("Bostadsbidrag"));
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(older, previous, thisMonth));

		final var types = service().previousCalculationIncomeTypes(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(types).containsExactlyInAnyOrder("Bostadsbidrag", "Dagersättning");
	}

	@Test
	void previousFamilyCarriesTheMembersTheirDeviationsAndTheCommonHouseholdCost() {
		final var previous = new Calculation().toDate(LocalDate.parse("2026-05-31"))
			.commonHouseholdCost(BigDecimal.valueOf(1234.0))
			.addPersonsItem(new CalculationPerson().partyId(APPLICANT_PARTY_ID).name("NILSSON KARIN"))
			.addPersonsItem(new CalculationPerson().partyId(CHILD_PARTY_ID).name("NILSSON OLLE")
				.deviationFromDate(LocalDate.parse("2026-05-01")).deviationToDate(LocalDate.parse("2026-05-15")));
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(previous));

		final var family = service().previousFamily(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(family.complete()).isTrue();
		assertThat(family.commonHouseholdCost()).isEqualByComparingTo("1234");
		assertThat(family.members()).containsExactly(
			new PreviousFamily.Member(APPLICANT_PARTY_ID, "NILSSON KARIN", null, null),
			new PreviousFamily.Member(CHILD_PARTY_ID, "NILSSON OLLE", LocalDate.of(2026, Month.MAY, 1), LocalDate.of(2026, Month.MAY, 15)));
		assertThat(family.members().get(1).hasDeviation()).isTrue();
		assertThat(family.members().getFirst().hasDeviation()).isFalse();
	}

	@Test
	void previousFamilyKeepsAMemberWithoutAPartyIdAndIsIncomplete() {
		final var previous = new Calculation().toDate(LocalDate.parse("2026-05-31"))
			.addPersonsItem(new CalculationPerson().partyId(APPLICANT_PARTY_ID).name("NILSSON KARIN"))
			.addPersonsItem(new CalculationPerson().partyId(null).name("NILSSON OLLE"));
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(previous));

		final var family = service().previousFamily(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(family.complete()).isFalse();
		assertThat(family.members()).containsExactly(
			new PreviousFamily.Member(APPLICANT_PARTY_ID, "NILSSON KARIN", null, null),
			new PreviousFamily.Member(null, "NILSSON OLLE", null, null));
	}

	@Test
	void previousFamilyIsEmptyWithoutAPreviousCalculation() {
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of());

		final var family = service().previousFamily(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(family.isEmpty()).isTrue();
		assertThat(family).isEqualTo(PreviousFamily.empty());
	}

	@Test
	void previousHouseholdFromLatestCalcBeforeApplicationMonthWithHousingCostAndNormSum() {
		final var older = new Calculation().toDate(LocalDate.parse("2026-03-31"))
			.addPersonsItem(new CalculationPerson().partyId(FORMER_MEMBER_PARTY_ID));
		final var previous = new Calculation().toDate(LocalDate.parse("2026-05-31"))
			.normSum(BigDecimal.valueOf(12345.0))
			.addPersonsItem(new CalculationPerson().partyId(APPLICANT_PARTY_ID))
			.addPersonsItem(new CalculationPerson().partyId(CHILD_PARTY_ID))
			// Lifecare's own catalogue names: "Boendekostnad" is the housing cost, "El 1" is not.
			.addExpensesItem(new CalculationExpense().type("Boendekostnad").approvedAmount(BigDecimal.valueOf(6000.0)))
			.addExpensesItem(new CalculationExpense().type("Boendekostnad").appliedAmount(BigDecimal.valueOf(1500.0))) // approved null -> applied
			.addExpensesItem(new CalculationExpense().type("El 1").approvedAmount(BigDecimal.valueOf(900.0))) // not housing
			.addExpensesItem(new CalculationExpense().type(null).approvedAmount(BigDecimal.valueOf(50.0))) // no type -> not housing
			.norm("Riksnorm 2026");
		final var current = new Calculation().toDate(LocalDate.parse("2026-06-30")); // not strictly before June -> excluded
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(older, previous, current));

		final var household = service().previousHousehold(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(household.partyIds()).containsExactlyInAnyOrder(APPLICANT_PARTY_ID, CHILD_PARTY_ID);
		assertThat(household.partyIdsComplete()).isTrue();
		assertThat(household.memberCount()).isEqualTo(2);
		assertThat(household.normSum()).isEqualTo(BigDecimal.valueOf(12345.0));
		assertThat(household.housingCost()).isEqualTo(BigDecimal.valueOf(7500.0)); // 6000 (approved) + 1500 (applied fallback)
		assertThat(household.norm()).isEqualTo("Riksnorm 2026");
	}

	@Test
	void previousHouseholdCountsAMemberWithoutAPartyIdAndIsIncomplete() {
		final var previous = new Calculation().toDate(LocalDate.parse("2026-05-31"))
			.addPersonsItem(new CalculationPerson().partyId(APPLICANT_PARTY_ID))
			.addPersonsItem(new CalculationPerson().partyId(null));
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(previous));

		final var household = service().previousHousehold(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(household.partyIds()).containsExactly(APPLICANT_PARTY_ID);
		assertThat(household.partyIdsComplete()).isFalse();
		assertThat(household.memberCount()).isEqualTo(2);
	}

	/** Keyed by the party ids careM's own draft person rows carry, so the Belopp column matches each member. */
	@Test
	void previousPersonAmountsKeyedByPartyId() {
		final var older = new Calculation().toDate(LocalDate.parse("2026-03-31"))
			.addPersonsItem(new CalculationPerson().partyId(APPLICANT_PARTY_ID).amount(BigDecimal.valueOf(999.0)));
		final var previous = new Calculation().toDate(LocalDate.parse("2026-05-31"))
			.addPersonsItem(new CalculationPerson().partyId(APPLICANT_PARTY_ID).amount(BigDecimal.valueOf(1431.0)))
			.addPersonsItem(new CalculationPerson().partyId(CHILD_PARTY_ID).amount(BigDecimal.valueOf(2100.0)))
			.addPersonsItem(new CalculationPerson().partyId(CO_APPLICANT_PARTY_ID)) // no amount -> skipped
			.addPersonsItem(new CalculationPerson().partyId(null).amount(BigDecimal.valueOf(50.0))); // no party id -> skipped
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(older, previous));

		final var amounts = service().previousPersonAmounts(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(amounts).containsOnly(
			entry(APPLICANT_PARTY_ID, BigDecimal.valueOf(1431.0)),
			entry(CHILD_PARTY_ID, BigDecimal.valueOf(2100.0)));
	}

	@Test
	void previousCalculationIncomeAmountsSumsBothSidesPerMappedType() {
		final var older = new Calculation().toDate(LocalDate.parse("2026-03-31"))
			.addIncomesItem(new CalculationIncome().type("Lön efter skatt").amountApplicant(BigDecimal.valueOf(999.0)));
		final var previous = new Calculation().toDate(LocalDate.parse("2026-05-31"))
			.addIncomesItem(new CalculationIncome().type("Lön efter skatt").amountApplicant(BigDecimal.valueOf(12000.0)).amountCoApplicant(BigDecimal.valueOf(3000.0)))
			.addIncomesItem(new CalculationIncome().type("Lön efter skatt").amountApplicant(BigDecimal.valueOf(500.0))) // same careM type -> merged
			.addIncomesItem(new CalculationIncome().type("Pension/SA/Livränta/Omvårdnadsbidrag").amountCoApplicant(BigDecimal.valueOf(1800.0))) // applicant side null -> 0
			.addIncomesItem(new CalculationIncome().type("Underhållsstöd").amountApplicant(BigDecimal.valueOf(1500.0)))
			.addIncomesItem(new CalculationIncome().type("Barnbidrag/Flerbarnstillägg").amountApplicant(BigDecimal.valueOf(1250.0))) // unmapped
			.addIncomesItem(new CalculationIncome().type("Barnpension").amountApplicant(BigDecimal.valueOf(2000.0))); // never a pension insurance
		final var current = new Calculation().toDate(LocalDate.parse("2026-06-30")); // not strictly before June
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(older, previous, current));

		final var amounts = service().previousCalculationIncomeAmounts(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(amounts).containsOnlyKeys("SALARY", "OCCUPATIONAL_PENSION_INSURANCE", "CHILD_SUPPORT");
		assertThat(amounts.get("SALARY")).isEqualByComparingTo("15500");
		assertThat(amounts.get("OCCUPATIONAL_PENSION_INSURANCE")).isEqualByComparingTo("1800");
		assertThat(amounts.get("CHILD_SUPPORT")).isEqualByComparingTo("1500");
	}

	@Test
	void previousCalculationIncomeTypeAmountsSumsBothSidesPerNormalisedTypeName() {
		final var previous = new Calculation().toDate(LocalDate.parse("2026-05-31"))
			.addIncomesItem(new CalculationIncome().type("Bostadsbidrag").amountApplicant(BigDecimal.valueOf(1000.0)).amountCoApplicant(BigDecimal.valueOf(250.0)))
			.addIncomesItem(new CalculationIncome().type(" bostadsbidrag ").amountApplicant(BigDecimal.valueOf(100.0))) // same type -> merged
			.addIncomesItem(new CalculationIncome().type("Barnbidrag/Flerbarnstillägg").amountCoApplicant(BigDecimal.valueOf(1250.0))) // applicant side null -> 0
			.addIncomesItem(new CalculationIncome().type(" ").amountApplicant(BigDecimal.valueOf(77.0))); // no type -> skipped
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(previous));

		final var amounts = service().previousCalculationIncomeTypeAmounts(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(amounts).hasValueSatisfying(map -> {
			assertThat(map).containsOnlyKeys("bostadsbidrag", "barnbidrag/flerbarnstillägg");
			assertThat(map.get("bostadsbidrag")).isEqualByComparingTo("1350");
			assertThat(map.get("barnbidrag/flerbarnstillägg")).isEqualByComparingTo("1250");
		});
	}

	@Test
	void previousCalculationIncomeTypeAmountsIsAnEmptyMapForAPreviousCalculationWithoutIncomes() {
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(new Calculation().toDate(LocalDate.parse("2026-05-31"))));

		assertThat(service().previousCalculationIncomeTypeAmounts(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE))).hasValue(Map.of());
	}

	@Test
	void previousCalculationIncomeTypeAmountsIsEmptyWhenThereIsNoPreviousCalculation() {
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(List.of(new Calculation().toDate(LocalDate.parse("2026-06-30"))));

		assertThat(service().previousCalculationIncomeTypeAmounts(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE))).isEmpty();
	}

	@Test
	void protectedIdentityFromAddressProtection() {
		when(integrationMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).thenReturn(Optional.of(new Person().addressProtection(true)));

		assertThat(service().hasProtectedIdentity(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).isTrue();
	}

	@Test
	void protectedIdentityFromProtectedRegistration() {
		when(integrationMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).thenReturn(Optional.of(new Person().protectedRegistration(true)));

		assertThat(service().hasProtectedIdentity(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).isTrue();
	}

	@Test
	void notProtectedWhenFlagsUnsetOrAbsent() {
		when(integrationMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).thenReturn(Optional.of(new Person()));

		assertThat(service().hasProtectedIdentity(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).isFalse();
	}

	/** A first-time applicant: Lifecare holds no record of them, so it cannot flag them (the integration answers empty). */
	@Test
	void notProtectedWhenNoPersonRecord() {
		when(integrationMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).thenReturn(Optional.empty());

		assertThat(service().hasProtectedIdentity(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).isFalse();
	}
}
