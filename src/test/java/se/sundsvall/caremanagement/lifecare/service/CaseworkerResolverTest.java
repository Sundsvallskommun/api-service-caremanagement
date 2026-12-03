package se.sundsvall.caremanagement.lifecare.service;

import generated.se.sundsvall.lifecarefamilycare.ApiPaginationCompositePersonBasedServiceDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedServiceDTO;
import generated.se.sundsvall.lifecarefamilycare.User;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.lifecare.integration.LifecareFamilyCare;

import static java.time.Month.JUNE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CaseworkerResolverTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String ERRAND_ID = "b82bd8ac-1507-4d9a-958d-369261eecc15";

	private static final String PERSON_ID = "199001011234";
	private static final LocalDate DATE = LocalDate.of(2026, JUNE, 1);
	private static final int LOOKBACK_MONTHS = 36;
	private static final int USERS_LIMIT = 1000;

	@Mock
	private LifecareFamilyCare lifecareFamilyCareIntegrationMock;

	private CaseworkerResolver resolver;

	@BeforeEach
	void setUp() {
		resolver = new CaseworkerResolver(lifecareFamilyCareIntegrationMock, LOOKBACK_MONTHS, USERS_LIMIT);
	}

	@Test
	void resolvesMostRecentServiceCaseworkerToUserIds() {
		when(lifecareFamilyCareIntegrationMock.getServices(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PERSON_ID), any(), any())).thenReturn(
			new ApiPaginationCompositePersonBasedServiceDTO()
				.addResultItem(new PersonBasedServiceDTO().startDate("2024-01-01").caseworker("Old Caseworker"))
				.addResultItem(new PersonBasedServiceDTO().startDate("2026-02-01").caseworker("Anna Andersson")));
		when(lifecareFamilyCareIntegrationMock.getUsers(MUNICIPALITY_ID, ERRAND_ID, USERS_LIMIT, null, null, null)).thenReturn(List.of(
			new User().id("9001").fullName("Anna Andersson").networkUserId("anna01ker")));

		final var resolved = resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE);

		assertThat(resolved).hasValueSatisfying(caseworker -> {
			assertThat(caseworker.caseworkerId()).isEqualTo("9001");
			assertThat(caseworker.assignedUserId()).isEqualTo("anna01ker");
			assertThat(caseworker.fullName()).isEqualTo("Anna Andersson");
		});
	}

	@Test
	void ignoresAClosedServiceSoAReturneeReachesTheDefaultAssignee() {
		// Verksamheten 2026-09-22: no open insats means the default handläggare, even for a person we recognise.
		when(lifecareFamilyCareIntegrationMock.getServices(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PERSON_ID), any(), any())).thenReturn(
			new ApiPaginationCompositePersonBasedServiceDTO()
				.addResultItem(new PersonBasedServiceDTO().startDate("2025-01-01").endDate("2025-11-30").caseworker("Anna Andersson")));

		assertThat(resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE)).isEmpty();
		verifyNoMoreInteractions(lifecareFamilyCareIntegrationMock);
	}

	@Test
	void picksTheOpenServiceOverAMoreRecentClosedOne() {
		when(lifecareFamilyCareIntegrationMock.getServices(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PERSON_ID), any(), any())).thenReturn(
			new ApiPaginationCompositePersonBasedServiceDTO()
				.addResultItem(new PersonBasedServiceDTO().startDate("2026-01-01").caseworker("Anna Andersson"))
				.addResultItem(new PersonBasedServiceDTO().startDate("2026-03-01").endDate("2026-04-30").caseworker("Old Caseworker")));
		when(lifecareFamilyCareIntegrationMock.getUsers(MUNICIPALITY_ID, ERRAND_ID, USERS_LIMIT, null, null, null)).thenReturn(List.of(
			new User().id("9001").fullName("Anna Andersson").networkUserId("anna01ker")));

		assertThat(resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE))
			.hasValueSatisfying(caseworker -> assertThat(caseworker.fullName()).isEqualTo("Anna Andersson"));
	}

	@Test
	void treatsAServiceEndingOnTheIntakeDateAsStillOpen() {
		when(lifecareFamilyCareIntegrationMock.getServices(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PERSON_ID), any(), any())).thenReturn(
			new ApiPaginationCompositePersonBasedServiceDTO()
				.addResultItem(new PersonBasedServiceDTO().startDate("2026-01-01").endDate("2026-06-01").caseworker("Anna Andersson")));
		when(lifecareFamilyCareIntegrationMock.getUsers(MUNICIPALITY_ID, ERRAND_ID, USERS_LIMIT, null, null, null)).thenReturn(List.of(
			new User().id("9001").fullName("Anna Andersson").networkUserId("anna01ker")));

		// The insats runs through its last day; the application arrives while it is still running.
		assertThat(resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE)).isPresent();
	}

	@Test
	void treatsAnUnreadableEndDateAsStillOpen() {
		// A wrongly kept caseworker is visible; a wrongly reassigned one looks like the routing working as intended.
		when(lifecareFamilyCareIntegrationMock.getServices(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PERSON_ID), any(), any())).thenReturn(
			new ApiPaginationCompositePersonBasedServiceDTO()
				.addResultItem(new PersonBasedServiceDTO().startDate("2026-01-01").endDate("inte ett datum").caseworker("Anna Andersson")));
		when(lifecareFamilyCareIntegrationMock.getUsers(MUNICIPALITY_ID, ERRAND_ID, USERS_LIMIT, null, null, null)).thenReturn(List.of(
			new User().id("9001").fullName("Anna Andersson").networkUserId("anna01ker")));

		assertThat(resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE)).isPresent();
	}

	@Test
	void treatsADatetimeEndDateTheSameWayAsADate() {
		when(lifecareFamilyCareIntegrationMock.getServices(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PERSON_ID), any(), any())).thenReturn(
			new ApiPaginationCompositePersonBasedServiceDTO()
				.addResultItem(new PersonBasedServiceDTO().startDate("2025-01-01").endDate("2025-11-30T00:00:00").caseworker("Anna Andersson")));

		assertThat(resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE)).isEmpty();
	}

	@Test
	void queriesServicesOverTheLookbackWindow() {
		when(lifecareFamilyCareIntegrationMock.getServices(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, LocalDate.parse("2023-06-01"), LocalDate.parse("2026-06-01")))
			.thenReturn(new ApiPaginationCompositePersonBasedServiceDTO());

		resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE);

		verify(lifecareFamilyCareIntegrationMock).getServices(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, LocalDate.parse("2023-06-01"), LocalDate.parse("2026-06-01"));
	}

	@Test
	void matchesFullNameCaseInsensitivelyAndTrimmed() {
		when(lifecareFamilyCareIntegrationMock.getServices(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PERSON_ID), any(), any())).thenReturn(
			new ApiPaginationCompositePersonBasedServiceDTO()
				.addResultItem(new PersonBasedServiceDTO().startDate("2026-02-01").caseworker("  anna andersson  ")));
		when(lifecareFamilyCareIntegrationMock.getUsers(MUNICIPALITY_ID, ERRAND_ID, USERS_LIMIT, null, null, null)).thenReturn(List.of(
			new User().id("9001").fullName("Anna Andersson").networkUserId("anna01ker")));

		assertThat(resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE)).map(ResolvedCaseworker::caseworkerId).contains("9001");
	}

	@Test
	void fallsBackToFamilyCareUserIdWhenNetworkUserIdBlank() {
		when(lifecareFamilyCareIntegrationMock.getServices(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PERSON_ID), any(), any())).thenReturn(
			new ApiPaginationCompositePersonBasedServiceDTO()
				.addResultItem(new PersonBasedServiceDTO().startDate("2026-02-01").caseworker("Anna Andersson")));
		when(lifecareFamilyCareIntegrationMock.getUsers(MUNICIPALITY_ID, ERRAND_ID, USERS_LIMIT, null, null, null)).thenReturn(List.of(
			new User().id("9001").fullName("Anna Andersson").networkUserId("   ")));

		assertThat(resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE)).map(ResolvedCaseworker::assignedUserId).contains("9001");
	}

	@Test
	void skipsDisabledUsersWhenMatching() {
		when(lifecareFamilyCareIntegrationMock.getServices(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PERSON_ID), any(), any())).thenReturn(
			new ApiPaginationCompositePersonBasedServiceDTO()
				.addResultItem(new PersonBasedServiceDTO().startDate("2026-02-01").caseworker("Anna Andersson")));
		when(lifecareFamilyCareIntegrationMock.getUsers(MUNICIPALITY_ID, ERRAND_ID, USERS_LIMIT, null, null, null)).thenReturn(List.of(
			new User().id("8000").fullName("Anna Andersson").networkUserId("old01ker").disabled(true),
			new User().id("9001").fullName("Anna Andersson").networkUserId("anna01ker")));

		assertThat(resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE)).map(ResolvedCaseworker::caseworkerId).contains("9001");
	}

	@Test
	void returnsEmptyWhenNoServices() {
		when(lifecareFamilyCareIntegrationMock.getServices(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PERSON_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedServiceDTO());

		assertThat(resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE)).isEmpty();
		verify(lifecareFamilyCareIntegrationMock, never()).getUsers(eq(MUNICIPALITY_ID), eq(ERRAND_ID), any(), any(), any(), any());
	}

	@Test
	void returnsEmptyWhenServicesResponseIsNull() {
		when(lifecareFamilyCareIntegrationMock.getServices(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PERSON_ID), any(), any())).thenReturn(null);

		assertThat(resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE)).isEmpty();
	}

	@Test
	void returnsEmptyWhenNoServiceCarriesACaseworker() {
		when(lifecareFamilyCareIntegrationMock.getServices(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PERSON_ID), any(), any())).thenReturn(
			new ApiPaginationCompositePersonBasedServiceDTO()
				.addResultItem(new PersonBasedServiceDTO().startDate("2026-02-01")));

		assertThat(resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE)).isEmpty();
		verify(lifecareFamilyCareIntegrationMock, never()).getUsers(eq(MUNICIPALITY_ID), eq(ERRAND_ID), any(), any(), any(), any());
	}

	@Test
	void returnsEmptyWhenNoUserMatchesTheCaseworkerName() {
		when(lifecareFamilyCareIntegrationMock.getServices(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PERSON_ID), any(), any())).thenReturn(
			new ApiPaginationCompositePersonBasedServiceDTO()
				.addResultItem(new PersonBasedServiceDTO().startDate("2026-02-01").caseworker("Anna Andersson")));
		when(lifecareFamilyCareIntegrationMock.getUsers(MUNICIPALITY_ID, ERRAND_ID, USERS_LIMIT, null, null, null)).thenReturn(List.of(
			new User().id("9001").fullName("Bertil Bertilsson").networkUserId("bertil01")));

		assertThat(resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE)).isEmpty();
	}

	@Test
	void ignoresServicesWithMissingOrGarbledStartDateWhenPickingMostRecent() {
		when(lifecareFamilyCareIntegrationMock.getServices(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PERSON_ID), any(), any())).thenReturn(
			new ApiPaginationCompositePersonBasedServiceDTO()
				.addResultItem(new PersonBasedServiceDTO().caseworker("No Date Caseworker"))
				.addResultItem(new PersonBasedServiceDTO().startDate("not-a-date").caseworker("Garbled Date Caseworker"))
				.addResultItem(new PersonBasedServiceDTO().startDate("2026-02-01").caseworker("Anna Andersson")));
		when(lifecareFamilyCareIntegrationMock.getUsers(MUNICIPALITY_ID, ERRAND_ID, USERS_LIMIT, null, null, null)).thenReturn(List.of(
			new User().id("9001").fullName("Anna Andersson").networkUserId("anna01ker")));

		assertThat(resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE)).map(ResolvedCaseworker::fullName).contains("Anna Andersson");
	}

	@Test
	void returnsEmptyWithoutUserLookupWhenServiceResultListIsNull() {
		when(lifecareFamilyCareIntegrationMock.getServices(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PERSON_ID), any(), any()))
			.thenReturn(new ApiPaginationCompositePersonBasedServiceDTO().result(null));

		assertThat(resolver.resolve(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, DATE)).isEmpty();
	}
}
