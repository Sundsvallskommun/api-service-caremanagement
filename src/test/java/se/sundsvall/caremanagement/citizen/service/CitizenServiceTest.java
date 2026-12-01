package se.sundsvall.caremanagement.citizen.service;

import generated.se.sundsvall.citizen.CitizenExtended;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.citizen.integration.CitizenClient;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@ExtendWith(MockitoExtension.class)
class CitizenServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String PARTY_ID = "f47ac10b-58cc-4372-a567-0e02b2c3d479";
	private static final String PERSONAL_NUMBER = "198001012389";

	@Mock
	private CitizenClient citizenClientMock;

	@InjectMocks
	private CitizenService service;

	@Test
	void resolvesPersonalNumber() {
		when(citizenClientMock.getPersonNumber(MUNICIPALITY_ID, PARTY_ID)).thenReturn(PERSONAL_NUMBER);

		assertThat(service.getPersonalNumber(MUNICIPALITY_ID, PARTY_ID)).contains(PERSONAL_NUMBER);
	}

	@Test
	void emptyWhenNoContent() {
		when(citizenClientMock.getPersonNumber(MUNICIPALITY_ID, PARTY_ID)).thenReturn(null);

		assertThat(service.getPersonalNumber(MUNICIPALITY_ID, PARTY_ID)).isEmpty();
	}

	@Test
	void emptyWhenBlank() {
		when(citizenClientMock.getPersonNumber(MUNICIPALITY_ID, PARTY_ID)).thenReturn("   ");

		assertThat(service.getPersonalNumber(MUNICIPALITY_ID, PARTY_ID)).isEmpty();
	}

	@Test
	void emptyWhenNotFound() {
		when(citizenClientMock.getPersonNumber(MUNICIPALITY_ID, PARTY_ID)).thenThrow(Problem.valueOf(NOT_FOUND, "citizen error"));

		assertThat(service.getPersonalNumber(MUNICIPALITY_ID, PARTY_ID)).isEmpty();
	}

	@Test
	void failsWhenUpstreamFails() {
		when(citizenClientMock.getPersonNumber(MUNICIPALITY_ID, PARTY_ID)).thenThrow(Problem.valueOf(BAD_GATEWAY, "citizen error"));

		assertThatThrownBy(() -> service.getPersonalNumber(MUNICIPALITY_ID, PARTY_ID))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY);
	}

	@ParameterizedTest
	@CsvSource(nullValues = "NULL", value = {
		"J, N", "N, J", "J, J", "j, N", "N, x", "J, NULL", "NULL, J"
	})
	void protectedWhenAFlagIsSet(final String classified, final String protectedNr) {
		when(citizenClientMock.getCitizen(MUNICIPALITY_ID, PARTY_ID, false))
			.thenReturn(new CitizenExtended().classified(classified).protectedNR(protectedNr));

		assertThat(service.hasProtectedIdentity(MUNICIPALITY_ID, PARTY_ID)).isTrue();
	}

	@ParameterizedTest
	@CsvSource(nullValues = "NULL", value = {
		"N, N", "n, N", "' N ', N", "NULL, NULL", "'', ''", "N, NULL", "NULL, N"
	})
	void notProtectedWhenNoFlagIsSet(final String classified, final String protectedNr) {
		when(citizenClientMock.getCitizen(MUNICIPALITY_ID, PARTY_ID, false))
			.thenReturn(new CitizenExtended().classified(classified).protectedNR(protectedNr));

		assertThat(service.hasProtectedIdentity(MUNICIPALITY_ID, PARTY_ID)).isFalse();
	}

	@Test
	void protectedWhenNoCitizenRecord() {
		when(citizenClientMock.getCitizen(MUNICIPALITY_ID, PARTY_ID, false)).thenReturn(null);

		assertThat(service.hasProtectedIdentity(MUNICIPALITY_ID, PARTY_ID)).isTrue();
	}
}
