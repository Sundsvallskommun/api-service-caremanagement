package se.sundsvall.caremanagement.lifecare.service;

import generated.se.sundsvall.lifecarefamilycare.ApiPaginationCompositePersonBasedAktualiseringDTO;
import generated.se.sundsvall.lifecarefamilycare.ApiPaginationCompositePersonBasedCalculationDTO;
import generated.se.sundsvall.lifecarefamilycare.ApiPaginationCompositePersonBasedDecisionDTO;
import generated.se.sundsvall.lifecarefamilycare.CommonCalculationExpenseDTO;
import generated.se.sundsvall.lifecarefamilycare.CommonCalculationIncomeDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedAktualiseringDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedCalculationDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedCalculationPersonDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedDecisionDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedDecisionPersonDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedPersonDTO;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.lifecare.integration.LifecareFamilyCare;
import se.sundsvall.caremanagement.lifecare.service.model.PreviousFamily;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static java.time.Month.JUNE;
import static java.time.Month.MARCH;
import static java.time.Month.MAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;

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
	private LifecareFamilyCare integrationMock;

	private LifecareCaseService service() {
		return new LifecareCaseService(integrationMock, 13, List.of("Aktuell"));
	}

	private void noActualisations() {
		when(integrationMock.getActualisations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedAktualiseringDTO());
	}

	private void noCalculations() {
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO());
	}

	@Test
	void footprintFromDecisionsWithMonthRangeAndCoApplicant() {
		final var decision = new PersonBasedDecisionDTO()
			.fromDate("2026-05-01")
			.toDate("2026-06-30")
			.addDecisionPersonDTOsItem(new PersonBasedDecisionPersonDTO().personId(CO_APPLICANT_PARTY_ID).isCoApplicant(true));

		noActualisations();
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedDecisionDTO().addResultItem(decision));
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().addResultItem(new PersonBasedCalculationDTO()));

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
			.thenReturn(new ApiPaginationCompositePersonBasedAktualiseringDTO()
				.addResultItem(new PersonBasedAktualiseringDTO().status("Aktuell")));
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedDecisionDTO());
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
			.thenReturn(new ApiPaginationCompositePersonBasedAktualiseringDTO()
				.addResultItem(new PersonBasedAktualiseringDTO().status("  aKtUeLl ")));
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedDecisionDTO());
		noCalculations();

		assertThat(service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE).hasOpenCase()).isTrue();
	}

	@Test
	void aStatusOutsideTheOpenVocabularyIsNotAnOpenCase() {
		when(integrationMock.getActualisations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedAktualiseringDTO()
				.addResultItem(new PersonBasedAktualiseringDTO().status("Avslutad")));
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedDecisionDTO());
		noCalculations();

		final var summary = service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(summary.hasFootprint()).isTrue();
		assertThat(summary.hasOpenCase()).isFalse();
	}

	@Test
	void anActualisationWithoutAReadableStatusLeavesTheOpenCaseUnknown() {
		// FamilyCare's status vocabulary is not fully confirmed — an unreadable status must report "unknown", not "closed".
		when(integrationMock.getActualisations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedAktualiseringDTO()
				.addResultItem(new PersonBasedAktualiseringDTO().status(" ")));
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedDecisionDTO());
		noCalculations();

		final var summary = service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(summary.hasFootprint()).isTrue();
		assertThat(summary.hasOpenCase()).isNull();
	}

	@Test
	void blankConfiguredStatusesAreIgnored() {
		when(integrationMock.getActualisations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedAktualiseringDTO()
				.addResultItem(new PersonBasedAktualiseringDTO().status("Aktuell")));
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedDecisionDTO());
		noCalculations();

		final var service = new LifecareCaseService(integrationMock, 13, List.of(" ", "Aktuell"));

		assertThat(service.summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE).hasOpenCase()).isTrue();
	}

	@Test
	void footprintFromCalculationOnly() {
		noActualisations();
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedDecisionDTO());
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().addResultItem(new PersonBasedCalculationDTO()));

		final var summary = service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(summary.hasFootprint()).isTrue();
		assertThat(summary.hasCalculation()).isTrue();
	}

	@Test
	void noFootprintYieldsEmptySummary() {
		noActualisations();
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedDecisionDTO());
		noCalculations();

		final var summary = service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(summary.hasFootprint()).isFalse();
		assertThat(summary.decisionMonths()).isEmpty();
		assertThat(summary.latestDecisionPeriod()).isNull();
		assertThat(summary.hasCalculation()).isFalse();
		assertThat(summary.hasCoApplicant()).isFalse();
	}

	@Test
	void nullCompositesAreToleratedAsEmpty() {
		when(integrationMock.getActualisations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any())).thenReturn(null);
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any())).thenReturn(null);
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any())).thenReturn(null);

		final var summary = service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(summary.hasFootprint()).isFalse();
		assertThat(summary.decisionMonths()).isEmpty();
	}

	@Test
	void decisionMonthsFromSingleDateAndCoApplicantScalar() {
		noActualisations();
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedDecisionDTO()
				.addResultItem(new PersonBasedDecisionDTO().toDate("2026-06-30").coApplicant("Bo Berg")));
		noCalculations();

		final var summary = service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(summary.decisionMonths()).containsExactly(YearMonth.of(2026, JUNE));
		assertThat(summary.hasCoApplicant()).isTrue();
	}

	@Test
	void latestDecisionDrivesPeriodAndConstellation() {
		final var older = new PersonBasedDecisionDTO().toDate("2026-03-31").coApplicant("Karl Karlsson");
		final var newer = new PersonBasedDecisionDTO().toDate("2026-05-31"); // no co-applicant
		noActualisations();
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedDecisionDTO().result(List.of(older, newer)));
		noCalculations();

		final var summary = service().summarize(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(summary.latestDecisionPeriod()).isEqualTo(YearMonth.of(2026, MAY));
		assertThat(summary.hasCoApplicant()).isFalse(); // newest decision has none
		assertThat(summary.decisionMonths()).containsExactlyInAnyOrder(YearMonth.of(2026, MARCH), YearMonth.of(2026, MAY));
	}

	@Test
	void latestRosterReadsLatestCalculationMembersAndFlaggedCoApplicant() {
		final var olderCalc = new PersonBasedCalculationDTO().toDate("2026-04-30")
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(FORMER_MEMBER_PARTY_ID).name("Old"));
		final var newerCalc = new PersonBasedCalculationDTO().toDate("2026-06-30")
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(APPLICANT_PARTY_ID).name("Anna"))
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(CHILD_PARTY_ID).name("Kid"));
		final var decision = new PersonBasedDecisionDTO().toDate("2026-06-30")
			.addDecisionPersonDTOsItem(new PersonBasedDecisionPersonDTO().personId(CO_APPLICANT_PARTY_ID).isCoApplicant(true));

		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().result(List.of(olderCalc, newerCalc)));
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedDecisionDTO().addResultItem(decision));

		final var roster = service().latestRoster(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(roster.applicant()).isEqualTo(APPLICANT_PARTY_ID);
		assertThat(roster.coApplicant()).isEqualTo(CO_APPLICANT_PARTY_ID);
		assertThat(roster.members()).extracting(LifecareRoster.Member::partyId).containsExactly(APPLICANT_PARTY_ID, CHILD_PARTY_ID);
		assertThat(roster.members()).extracting(LifecareRoster.Member::name).containsExactly("Anna", "Kid");
	}

	@Test
	void latestRosterKeepsAPersonWithoutAPartyIdByNameAndFallsBackToScalarCoApplicant() {
		final var calc = new PersonBasedCalculationDTO().toDate("2026-06-30")
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(APPLICANT_PARTY_ID).name("Anna"))
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(null).name("Kid"));

		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().addResultItem(calc));
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedDecisionDTO()
				.addResultItem(new PersonBasedDecisionDTO().toDate("2026-06-30").coApplicant("Bo Berg")));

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
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO());
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedDecisionDTO());

		final var roster = service().latestRoster(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(roster.applicant()).isEqualTo(APPLICANT_PARTY_ID);
		assertThat(roster.coApplicant()).isNull();
		assertThat(roster.members()).isEmpty();
	}

	@Test
	void latestRosterToleratesNullComposites() {
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any())).thenReturn(null);
		when(integrationMock.getDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any())).thenReturn(null);

		final var roster = service().latestRoster(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, REFERENCE);

		assertThat(roster.members()).isEmpty();
		assertThat(roster.coApplicant()).isNull();
	}

	@Test
	void previousCalculationIncomeTypesFromLatestCalcBeforeApplicationMonth() {
		final var older = new PersonBasedCalculationDTO().toDate("2026-03-31")
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type("Aktivitetsstöd"));
		final var previous = new PersonBasedCalculationDTO().toDate("2026-05-31")
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type("Bostadsbidrag"))
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type("Dagersättning"))
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type("Bostadsbidrag")); // duplicate collapses
		final var thisMonth = new PersonBasedCalculationDTO().toDate("2026-06-30")
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type("Bostadsbidrag"));
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().result(List.of(older, previous, thisMonth)));

		final var types = service().previousCalculationIncomeTypes(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(types).containsExactlyInAnyOrder("Bostadsbidrag", "Dagersättning");
	}

	@Test
	void previousCalculationIncomeTypesEmptyWhenNoPriorCalc() {
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any())).thenReturn(null);

		assertThat(service().previousCalculationIncomeTypes(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE))).isEmpty();
	}

	@Test
	void previousFamilyCarriesTheMembersTheirDeviationsAndTheCommonHouseholdCost() {
		final var previous = new PersonBasedCalculationDTO().toDate("2026-05-31")
			.commonHouseholdCost(1234.0)
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(APPLICANT_PARTY_ID).name("NILSSON KARIN"))
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(CHILD_PARTY_ID).name("NILSSON OLLE")
				.deviationFromDate("2026-05-01T00:00:00").deviationToDate("2026-05-15"));
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().result(List.of(previous)));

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
		final var previous = new PersonBasedCalculationDTO().toDate("2026-05-31")
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(APPLICANT_PARTY_ID).name("NILSSON KARIN"))
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(null).name("NILSSON OLLE"));
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().result(List.of(previous)));

		final var family = service().previousFamily(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(family.complete()).isFalse();
		assertThat(family.members()).containsExactly(
			new PreviousFamily.Member(APPLICANT_PARTY_ID, "NILSSON KARIN", null, null),
			new PreviousFamily.Member(null, "NILSSON OLLE", null, null));
	}

	@Test
	void previousFamilyLeavesAnUnreadableDeviationDateUnset() {
		final var previous = new PersonBasedCalculationDTO().toDate("2026-05-31")
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(APPLICANT_PARTY_ID).deviationFromDate("not a date"));
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().result(List.of(previous)));

		final var family = service().previousFamily(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(family.commonHouseholdCost()).isNull();
		assertThat(family.members()).extracting(PreviousFamily.Member::partyId).containsExactly(APPLICANT_PARTY_ID);
		assertThat(family.members().getFirst().deviationFrom()).isNull();
	}

	@Test
	void previousFamilyIsEmptyWithoutAPreviousCalculation() {
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().result(List.of()));

		final var family = service().previousFamily(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(family.isEmpty()).isTrue();
		assertThat(family).isEqualTo(PreviousFamily.empty());
	}

	@Test
	void previousHouseholdFromLatestCalcBeforeApplicationMonthWithHousingCostAndNormSum() {
		final var older = new PersonBasedCalculationDTO().toDate("2026-03-31")
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(FORMER_MEMBER_PARTY_ID));
		final var previous = new PersonBasedCalculationDTO().toDate("2026-05-31")
			.normSum(12345.0)
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(APPLICANT_PARTY_ID))
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(CHILD_PARTY_ID))
			// Lifecare's own catalogue names: "Boendekostnad" is the housing cost, "El 1" is not.
			.addCalculationExpensesDTOsItem(new CommonCalculationExpenseDTO().type("Boendekostnad").approvedAmount(6000.0))
			.addCalculationExpensesDTOsItem(new CommonCalculationExpenseDTO().type("Boendekostnad").appliedAmount(1500.0)) // approved null -> applied
			.addCalculationExpensesDTOsItem(new CommonCalculationExpenseDTO().type("El 1").approvedAmount(900.0)) // not housing
			.addCalculationExpensesDTOsItem(new CommonCalculationExpenseDTO().type(null).approvedAmount(50.0)) // no type -> not housing
			.norm("Riksnorm 2026");
		final var current = new PersonBasedCalculationDTO().toDate("2026-06-30"); // not strictly before June -> excluded
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().result(List.of(older, previous, current)));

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
		final var previous = new PersonBasedCalculationDTO().toDate("2026-05-31")
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(APPLICANT_PARTY_ID))
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(null));
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().result(List.of(previous)));

		final var household = service().previousHousehold(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(household.partyIds()).containsExactly(APPLICANT_PARTY_ID);
		assertThat(household.partyIdsComplete()).isFalse();
		assertThat(household.memberCount()).isEqualTo(2);
	}

	/** Keyed by the party ids careM's own draft person rows carry, so the Belopp column matches each member. */
	@Test
	void previousPersonAmountsKeyedByPartyId() {
		final var older = new PersonBasedCalculationDTO().toDate("2026-03-31")
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(APPLICANT_PARTY_ID).amount(999.0));
		final var previous = new PersonBasedCalculationDTO().toDate("2026-05-31")
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(APPLICANT_PARTY_ID).amount(1431.0))
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(CHILD_PARTY_ID).amount(2100.0))
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(CO_APPLICANT_PARTY_ID)) // no amount -> skipped
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId(null).amount(50.0)); // no party id -> skipped
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().result(List.of(older, previous)));

		final var amounts = service().previousPersonAmounts(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(amounts).containsOnly(
			entry(APPLICANT_PARTY_ID, BigDecimal.valueOf(1431.0)),
			entry(CHILD_PARTY_ID, BigDecimal.valueOf(2100.0)));
	}

	@Test
	void previousPersonAmountsEmptyWhenNoPriorCalculation() {
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any())).thenReturn(null);

		assertThat(service().previousPersonAmounts(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE))).isEmpty();
	}

	@Test
	void previousHouseholdEmptyWhenNoPriorCalculation() {
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any())).thenReturn(null);

		final var household = service().previousHousehold(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(household.partyIds()).isEmpty();
		assertThat(household.memberCount()).isZero();
		assertThat(household.normSum()).isNull();
		assertThat(household.housingCost()).isNull();
		assertThat(household.norm()).isNull();
	}

	@Test
	void previousCalculationIncomeAmountsSumsBothSidesPerMappedType() {
		final var older = new PersonBasedCalculationDTO().toDate("2026-03-31")
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type("Lön efter skatt").amountApplicant(999.0));
		final var previous = new PersonBasedCalculationDTO().toDate("2026-05-31")
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type("Lön efter skatt").amountApplicant(12000.0).amountCoApplicant(3000.0))
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type("Lön efter skatt").amountApplicant(500.0)) // same careM type -> merged
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type("Pension/SA/Livränta/Omvårdnadsbidrag").amountCoApplicant(1800.0)) // applicant side null -> 0
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type("Underhållsstöd").amountApplicant(1500.0))
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type("Barnbidrag/Flerbarnstillägg").amountApplicant(1250.0)) // unmapped
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type("Barnpension").amountApplicant(2000.0)); // never a pension insurance
		final var current = new PersonBasedCalculationDTO().toDate("2026-06-30"); // not strictly before June
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().result(List.of(older, previous, current)));

		final var amounts = service().previousCalculationIncomeAmounts(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE));

		assertThat(amounts).containsOnlyKeys("SALARY", "OCCUPATIONAL_PENSION_INSURANCE", "CHILD_SUPPORT");
		assertThat(amounts.get("SALARY")).isEqualByComparingTo("15500");
		assertThat(amounts.get("OCCUPATIONAL_PENSION_INSURANCE")).isEqualByComparingTo("1800");
		assertThat(amounts.get("CHILD_SUPPORT")).isEqualByComparingTo("1500");
	}

	@Test
	void previousCalculationIncomeAmountsEmptyWhenNoPriorCalculation() {
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any())).thenReturn(null);

		assertThat(service().previousCalculationIncomeAmounts(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE))).isEmpty();
	}

	@Test
	void previousCalculationIncomeTypeAmountsSumsBothSidesPerNormalisedTypeName() {
		final var previous = new PersonBasedCalculationDTO().toDate("2026-05-31")
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type("Bostadsbidrag").amountApplicant(1000.0).amountCoApplicant(250.0))
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type(" bostadsbidrag ").amountApplicant(100.0)) // same type -> merged
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type("Barnbidrag/Flerbarnstillägg").amountCoApplicant(1250.0)) // applicant side null -> 0
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type(" ").amountApplicant(77.0)); // no type -> skipped
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().result(List.of(previous)));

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
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().result(List.of(new PersonBasedCalculationDTO().toDate("2026-05-31"))));

		assertThat(service().previousCalculationIncomeTypeAmounts(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE))).hasValue(Map.of());
	}

	@Test
	void previousCalculationIncomeTypeAmountsIsEmptyWhenThereIsNoPreviousCalculation() {
		when(integrationMock.getCalculations(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().result(List.of(new PersonBasedCalculationDTO().toDate("2026-06-30"))));

		assertThat(service().previousCalculationIncomeTypeAmounts(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID, YearMonth.of(2026, JUNE))).isEmpty();
	}

	@Test
	void protectedIdentityFromAddressProtection() {
		when(integrationMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).thenReturn(new PersonBasedPersonDTO().addressProtection(true));

		assertThat(service().hasProtectedIdentity(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).isTrue();
	}

	@Test
	void protectedIdentityFromProtectedRegistration() {
		when(integrationMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).thenReturn(new PersonBasedPersonDTO().protectedRegistration(true));

		assertThat(service().hasProtectedIdentity(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).isTrue();
	}

	@Test
	void notProtectedWhenFlagsUnsetOrAbsent() {
		when(integrationMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).thenReturn(new PersonBasedPersonDTO());

		assertThat(service().hasProtectedIdentity(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).isFalse();
	}

	/** A first-time applicant: Lifecare holds no record of them, so it cannot flag them (the integrations answer null). */
	@Test
	void notProtectedWhenNoPersonRecord() {
		when(integrationMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).thenReturn(null);

		assertThat(service().hasProtectedIdentity(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).isFalse();
	}

	/** Anything but a missing person is a failure the caller must see — the errand gate fails closed on it. */
	@Test
	void protectedIdentityLookupFailurePropagates() {
		when(integrationMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID)).thenThrow(Problem.valueOf(BAD_GATEWAY, "Error fetching person in Lifecare FamilyCare: RuntimeException"));

		assertThatThrownBy(() -> service().hasProtectedIdentity(MUNICIPALITY_ID, ERRAND_ID, APPLICANT_PARTY_ID))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY);
	}

	@Test
	void toYearMonthHandlesVariousFormats() {
		assertThat(LifecareCaseService.toYearMonth("2026-06")).contains(YearMonth.of(2026, JUNE));
		assertThat(LifecareCaseService.toYearMonth("2026-06-15")).contains(YearMonth.of(2026, JUNE));
		assertThat(LifecareCaseService.toYearMonth("2026-06-15T08:30:00")).contains(YearMonth.of(2026, JUNE));
		assertThat(LifecareCaseService.toYearMonth("2026-06-15 08:30:00")).contains(YearMonth.of(2026, JUNE));
		assertThat(LifecareCaseService.toYearMonth(null)).isEmpty();
		assertThat(LifecareCaseService.toYearMonth("  ")).isEmpty();
		assertThat(LifecareCaseService.toYearMonth("2026")).isEmpty();
		assertThat(LifecareCaseService.toYearMonth("garbage")).isEmpty();
		assertThat(LifecareCaseService.toYearMonth("2026-13")).isEmpty();
	}
}
