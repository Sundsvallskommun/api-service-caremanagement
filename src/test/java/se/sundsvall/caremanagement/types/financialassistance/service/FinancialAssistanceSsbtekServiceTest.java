package se.sundsvall.caremanagement.types.financialassistance.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.citizen.service.CitizenService;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.eventlog.spi.FinancialAidAccessLog;
import se.sundsvall.caremanagement.financialaid.integration.FinancialAidIntegration;
import se.sundsvall.caremanagement.stakeholders.api.model.Stakeholder;
import se.sundsvall.caremanagement.stakeholders.service.StakeholderService;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaChild;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaPerson;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static java.time.Month.APRIL;
import static java.time.Month.DECEMBER;
import static java.time.Month.JANUARY;
import static java.time.Month.JUNE;
import static java.time.Month.MARCH;
import static java.time.Month.OCTOBER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@ExtendWith(MockitoExtension.class)
class FinancialAssistanceSsbtekServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String APPLICANT_PARTY_ID = "f47ac10b-58cc-4372-a567-0e02b2c3d479";
	private static final String PERSONAL_NUMBER = "199001011234";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String ERRAND_ID = "8d6a1d52-6f8c-4a64-9a55-0b8e9f7b2c11";
	private static final String CO_APPLICANT_PARTY_ID = "0c9f2a8e-3d41-4b7a-9c2e-5f6a7b8c9d01";
	private static final String CHILD_PARTY_ID = "5b1e7c3a-9d2f-4e8b-a6c4-1f0d2e3c4b5a";
	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-11T10:00:00Z"), ZoneId.of("Europe/Stockholm"));
	private static final LocalDate TODAY = LocalDate.of(2026, DECEMBER, 11);

	@Mock
	private ErrandService errandServiceMock;

	@Mock
	private StakeholderService stakeholderServiceMock;

	@Mock
	private FinancialAssistanceRepository financialAssistanceRepositoryMock;

	@Mock
	private CitizenService citizenServiceMock;

	@Mock
	private FinancialAidIntegration financialAidIntegrationMock;

	@Mock
	private FinancialAidAccessLog accessLogMock;

	private FinancialAssistanceSsbtekService service;

	/** The errand's applicant is resolved from its stakeholders, the way the beredning resolves it. */
	@BeforeEach
	void householdOfOneApplicant() {
		service = new FinancialAssistanceSsbtekService(errandServiceMock, stakeholderServiceMock, financialAssistanceRepositoryMock, citizenServiceMock,
			financialAidIntegrationMock, accessLogMock, CLOCK);
		lenient().when(stakeholderServiceMock.readAll(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID))
			.thenReturn(List.of(Stakeholder.create().withRole("APPLICANT").withExternalId(APPLICANT_PARTY_ID)));
	}

	@Test
	void getBasisReadsTheCoApplicantFromTheErrandsPersons() {
		// no co-applicant stakeholder; the application's person row carries the co-applicant
		when(financialAssistanceRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(Optional.of(FinancialAssistanceEntity.create()
			.withPersons(List.of(FaPerson.create().withRole("CO_APPLICANT").withPartyId(CO_APPLICANT_PARTY_ID)))));
		when(citizenServiceMock.getPersonalNumber(MUNICIPALITY_ID, CO_APPLICANT_PARTY_ID)).thenReturn(Optional.of("199202021234"));
		when(financialAidIntegrationMock.getFinancialAidBasis(MUNICIPALITY_ID, "199202021234", "2026-01-01", "2026-03-31")).thenReturn(Map.of());

		final var result = service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "CO_APPLICANT", null, LocalDate.of(2026, JANUARY, 1), LocalDate.of(2026, MARCH, 31));

		assertThat(result.getAgencies()).isEmpty();
		verify(errandServiceMock).readErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);
		verify(accessLogMock).recordRead(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "ssbtek", "Läste SSBTEK för CO_APPLICANT, 2026-01-01 till 2026-03-31");
	}

	@Test
	void getBasisIsNotServedWhenTheReadCannotBeLogged() {
		when(citizenServiceMock.getPersonalNumber(MUNICIPALITY_ID, APPLICANT_PARTY_ID)).thenReturn(Optional.of(PERSONAL_NUMBER));
		when(financialAidIntegrationMock.getFinancialAidBasis(MUNICIPALITY_ID, PERSONAL_NUMBER, "2026-01-01", "2026-03-31")).thenReturn(Map.of());
		doThrow(new IllegalStateException("db down")).when(accessLogMock)
			.recordRead(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "ssbtek", "Läste SSBTEK för APPLICANT, 2026-01-01 till 2026-03-31");

		assertThatThrownBy(() -> service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "APPLICANT", null, LocalDate.of(2026, JANUARY, 1), LocalDate.of(2026, MARCH, 31)))
			.isInstanceOf(IllegalStateException.class)
			.hasMessage("db down");
	}

	@Test
	void getBasisReadsAHouseholdChildNamedOnTheApplication() {
		when(financialAssistanceRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(Optional.of(FinancialAssistanceEntity.create()
			.withChildren(List.of(FaChild.create().withPartyId("11111111-2222-3333-4444-555555555555"), FaChild.create().withPartyId(CHILD_PARTY_ID)))));
		when(citizenServiceMock.getPersonalNumber(MUNICIPALITY_ID, CHILD_PARTY_ID)).thenReturn(Optional.of("201001011234"));
		when(financialAidIntegrationMock.getFinancialAidBasis(MUNICIPALITY_ID, "201001011234", "2026-01-01", "2026-03-31")).thenReturn(Map.of());

		final var result = service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "CHILD", CHILD_PARTY_ID, LocalDate.of(2026, JANUARY, 1), LocalDate.of(2026, MARCH, 31));

		assertThat(result.getAgencies()).isEmpty();
		verify(errandServiceMock).readErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);
		verify(accessLogMock).recordRead(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "ssbtek", "Läste SSBTEK för CHILD " + CHILD_PARTY_ID + ", 2026-01-01 till 2026-03-31");
		verifyNoInteractions(stakeholderServiceMock);
	}

	@Test
	void getBasisIs404ForAChildNotInTheHousehold() {
		when(financialAssistanceRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(Optional.of(FinancialAssistanceEntity.create()
			.withChildren(List.of(FaChild.create().withPartyId("11111111-2222-3333-4444-555555555555")))));

		assertThatThrownBy(() -> service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "CHILD", CHILD_PARTY_ID, null, null))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", NOT_FOUND)
			.hasMessageContaining("has no household child with partyId " + CHILD_PARTY_ID);
		verifyNoInteractions(citizenServiceMock, financialAidIntegrationMock, accessLogMock);
	}

	@Test
	void getBasisIs404ForAChildWhenTheErrandHasNoChildren() {
		when(financialAssistanceRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(Optional.of(FinancialAssistanceEntity.create()));

		assertThatThrownBy(() -> service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "CHILD", CHILD_PARTY_ID, null, null))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", NOT_FOUND);
		verifyNoInteractions(citizenServiceMock, financialAidIntegrationMock, accessLogMock);
	}

	@Test
	void getBasisRequiresAChildPartyIdForAChild() {
		assertThatThrownBy(() -> service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "CHILD", null, null, null))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasMessageContaining("'childPartyId' is required when person is CHILD");
		verifyNoInteractions(errandServiceMock, financialAssistanceRepositoryMock, citizenServiceMock, financialAidIntegrationMock, accessLogMock);
	}

	@Test
	void getBasisRejectsAChildPartyIdForAnAdult() {
		assertThatThrownBy(() -> service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "APPLICANT", CHILD_PARTY_ID, null, null))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasMessageContaining("'childPartyId' is only allowed when person is CHILD");
		verifyNoInteractions(errandServiceMock, financialAssistanceRepositoryMock, citizenServiceMock, financialAidIntegrationMock, accessLogMock);
	}

	@Test
	void getBasisIs404WithoutAMemberInTheRole() {
		when(financialAssistanceRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "CO_APPLICANT", null, null, null))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", NOT_FOUND)
			.hasMessageContaining("has no household member with role CO_APPLICANT");
		verifyNoInteractions(citizenServiceMock, financialAidIntegrationMock, accessLogMock);
	}

	@Test
	void getBasisIs404ForAnErrandOutsideTheNamespace() {
		when(errandServiceMock.readErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenThrow(Problem.valueOf(NOT_FOUND, "No errand"));

		assertThatThrownBy(() -> service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "APPLICANT", null, null, null))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", NOT_FOUND);
		verifyNoInteractions(stakeholderServiceMock, citizenServiceMock, financialAidIntegrationMock);
	}

	@Test
	void getBasisResolvesPartyAndReturnsOnlyThePaymentFields() {
		final var agencies = Map.<String, Map<String, Object>>of(
			"af", Map.of("Svar", Map.of("IdentitetsbeteckningFysiskPerson", PERSONAL_NUMBER, "Fornamn", "Test", "Efternamn", "Testsson")),
			"fk", Map.of(
				"formansinformation", Map.of(
					"generellPersoninformation", List.of(Map.of("personnummer", PERSONAL_NUMBER, "foddes", "1990-01-01")),
					"utbetalningsuppgift", List.of(Map.of(
						"formansfamilj", Map.of("id", "BOB", "beskrivning", "Bostadsbidrag"),
						"datum", "2026-03-25",
						"nettobelopp", Map.of("summa", 4500, "valuta", "SEK"),
						"utbetalningsmottagare", Map.of("personnummer", PERSONAL_NUMBER, "namn", "Test Testsson")))),
				"utlamnare", List.of(Map.of("utlamnare", Map.of("kod", "FK", "namn", "Försäkringskassan")))),
			"so", Map.of("IdentificationNumber", PERSONAL_NUMBER, "NamnIngivare", "Testkommun"));
		when(citizenServiceMock.getPersonalNumber(MUNICIPALITY_ID, APPLICANT_PARTY_ID)).thenReturn(Optional.of(PERSONAL_NUMBER));
		when(financialAidIntegrationMock.getFinancialAidBasis(MUNICIPALITY_ID, PERSONAL_NUMBER, "2026-01-01", "2026-03-31")).thenReturn(agencies);

		final var result = service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "APPLICANT", null, LocalDate.of(2026, JANUARY, 1), LocalDate.of(2026, MARCH, 31));

		assertThat(result.getFrom()).isEqualTo(LocalDate.of(2026, JANUARY, 1));
		assertThat(result.getTo()).isEqualTo(LocalDate.of(2026, MARCH, 31));
		assertThat(result.getAgencies()).isEqualTo(Map.of(
			"fk", Map.of("formansinformation", Map.of("utbetalningsuppgift", List.of(Map.of(
				"formansfamilj", Map.of("beskrivning", "Bostadsbidrag"),
				"datum", "2026-03-25",
				"nettobelopp", Map.of("summa", 4500))))),
			"so", Map.of()));
		assertThat(result.getAgencies().toString()).doesNotContain(PERSONAL_NUMBER, "Testsson", "Testkommun");
		verify(financialAidIntegrationMock).getFinancialAidBasis(MUNICIPALITY_ID, PERSONAL_NUMBER, "2026-01-01", "2026-03-31");
		verify(accessLogMock).recordRead(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "ssbtek", "Läste SSBTEK för APPLICANT, 2026-01-01 till 2026-03-31");
	}

	@Test
	void getBasisDefaultsToTheThreeRulePeriods() {
		when(citizenServiceMock.getPersonalNumber(MUNICIPALITY_ID, APPLICANT_PARTY_ID)).thenReturn(Optional.of(PERSONAL_NUMBER));
		when(financialAidIntegrationMock.getFinancialAidBasis(any(), any(), any(), any())).thenReturn(Map.of());

		final var result = service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "APPLICANT", null, null, null);

		assertThat(result.getFrom()).isEqualTo(LocalDate.of(2026, OCTOBER, 1));
		assertThat(result.getTo()).isEqualTo(TODAY);
		verify(financialAidIntegrationMock).getFinancialAidBasis(MUNICIPALITY_ID, PERSONAL_NUMBER, "2026-10-01", "2026-12-11");
	}

	@Test
	void getBasisReadsAFutureEndUpToToday() {
		when(citizenServiceMock.getPersonalNumber(MUNICIPALITY_ID, APPLICANT_PARTY_ID)).thenReturn(Optional.of(PERSONAL_NUMBER));
		when(financialAidIntegrationMock.getFinancialAidBasis(any(), any(), any(), any())).thenReturn(Map.of());

		final var result = service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "APPLICANT", null, LocalDate.of(2026, OCTOBER, 1), LocalDate.of(2026, DECEMBER, 31));

		assertThat(result.getFrom()).isEqualTo(LocalDate.of(2026, OCTOBER, 1));
		assertThat(result.getTo()).isEqualTo(TODAY);
		verify(financialAidIntegrationMock).getFinancialAidBasis(MUNICIPALITY_ID, PERSONAL_NUMBER, "2026-10-01", "2026-12-11");
		verify(accessLogMock).recordRead(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "ssbtek", "Läste SSBTEK för APPLICANT, 2026-10-01 till 2026-12-11");
	}

	@Test
	void getBasisRejectsAStartAfterToday() {
		when(citizenServiceMock.getPersonalNumber(MUNICIPALITY_ID, APPLICANT_PARTY_ID)).thenReturn(Optional.of(PERSONAL_NUMBER));

		assertThatThrownBy(() -> service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "APPLICANT", null, LocalDate.of(2027, JANUARY, 1), null))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST);

		verifyNoInteractions(financialAidIntegrationMock, accessLogMock);
	}

	@Test
	void getBasisDerivesEndFromGivenStart() {
		when(citizenServiceMock.getPersonalNumber(MUNICIPALITY_ID, APPLICANT_PARTY_ID)).thenReturn(Optional.of(PERSONAL_NUMBER));
		when(financialAidIntegrationMock.getFinancialAidBasis(any(), any(), any(), any())).thenReturn(Map.of());

		final var result = service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "APPLICANT", null, LocalDate.of(2026, APRIL, 10), null);

		assertThat(result.getFrom()).isEqualTo(LocalDate.of(2026, APRIL, 10));
		assertThat(result.getTo()).isEqualTo(LocalDate.of(2026, JUNE, 30));
	}

	@Test
	void getBasisDerivesStartFromGivenEnd() {
		when(citizenServiceMock.getPersonalNumber(MUNICIPALITY_ID, APPLICANT_PARTY_ID)).thenReturn(Optional.of(PERSONAL_NUMBER));
		when(financialAidIntegrationMock.getFinancialAidBasis(any(), any(), any(), any())).thenReturn(Map.of());

		final var result = service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "APPLICANT", null, null, LocalDate.of(2026, JUNE, 15));

		assertThat(result.getFrom()).isEqualTo(LocalDate.of(2026, APRIL, 1));
		assertThat(result.getTo()).isEqualTo(LocalDate.of(2026, JUNE, 15));
	}

	@Test
	void getBasisRendersAMissingAnswerAsAnEmptyMap() {
		when(citizenServiceMock.getPersonalNumber(MUNICIPALITY_ID, APPLICANT_PARTY_ID)).thenReturn(Optional.of(PERSONAL_NUMBER));
		when(financialAidIntegrationMock.getFinancialAidBasis(any(), any(), any(), any())).thenReturn(null);

		final var result = service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "APPLICANT", null, null, null);

		assertThat(result.getAgencies()).isNotNull().isEmpty();
	}

	@Test
	void getBasisThrowsNotFoundForUnknownParty() {
		when(citizenServiceMock.getPersonalNumber(MUNICIPALITY_ID, APPLICANT_PARTY_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "APPLICANT", null, null, null))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", NOT_FOUND);

		verifyNoInteractions(financialAidIntegrationMock, accessLogMock);
	}

	@Test
	void getBasisRejectsAnInvertedPeriodBeforeCallingSsbtek() {
		when(citizenServiceMock.getPersonalNumber(MUNICIPALITY_ID, APPLICANT_PARTY_ID)).thenReturn(Optional.of(PERSONAL_NUMBER));

		assertThatThrownBy(() -> service.getBasis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "APPLICANT", null, LocalDate.of(2026, JUNE, 1), LocalDate.of(2026, JANUARY, 1)))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST);

		verify(financialAidIntegrationMock, never()).getFinancialAidBasis(any(), any(), any(), any());
	}
}
