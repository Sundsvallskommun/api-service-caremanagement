package se.sundsvall.caremanagement.types.financialassistance.service.event;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.process.service.ProcessEventPublisher;
import se.sundsvall.caremanagement.process.service.ProcessStartVariables;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaPerson;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUG_RENEWAL;

@ExtendWith(MockitoExtension.class)
class FinancialAssistanceProcessStarterTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String ERRAND_ID = "errand-1";
	private static final String APPLICANT_PARTY_ID = "f47ac10b-58cc-4372-a567-0e02b2c3d479";
	private static final String CO_APPLICANT_PARTY_ID = "a1b2c3d4-e5f6-7890-abcd-ef1234567890";

	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-11T10:00:00Z"), ZoneId.of("Europe/Stockholm"));

	@Mock
	private ProcessEventPublisher processEventPublisherMock;

	private FinancialAssistanceProcessStarter starter;

	@BeforeEach
	void setUp() {
		starter = new FinancialAssistanceProcessStarter(processEventPublisherMock, CLOCK);
	}

	@ParameterizedTest
	@CsvSource({
		"financial-assistance-renewal,rakel-ekonomiskt-bistand-ateransokan",
		"financial-assistance-supplementary,rakel-ekonomiskt-bistand-tillaggsansokan",
		"financial-assistance-new,rakel-ekonomiskt-bistand-nyansokan"
	})
	void startForPicksTheProcessOfTheType(final String slug, final String processKey) {
		starter.startFor(slug, MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, household(2026, 6));

		verify(processEventPublisherMock).publishStart(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, processKey,
			new ProcessStartVariables(APPLICANT_PARTY_ID, CO_APPLICANT_PARTY_ID, "2026-06", "2026-04-01", "2026-06-30"));
	}

	@ParameterizedTest
	@CsvSource({
		"2026,12,2026-12,2026-10-01,2026-12-11",
		"2027,1,2027-01,2026-11-01,2026-12-11"
	})
	void startForEndsTheWindowTodayAtTheLatest(final int year, final int month, final String applicationMonth, final String fromDate, final String toDate) {
		starter.startFor(SLUG_RENEWAL, MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, household(year, month));

		verify(processEventPublisherMock).publishStart(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "rakel-ekonomiskt-bistand-ateransokan",
			new ProcessStartVariables(APPLICANT_PARTY_ID, CO_APPLICANT_PARTY_ID, applicationMonth, fromDate, toDate));
	}

	@Test
	void startForWithoutCoApplicantOrPeriod() {
		final var entity = FinancialAssistanceEntity.create()
			.withErrandId(ERRAND_ID)
			.withPersons(List.of(FaPerson.create().withRole("APPLICANT").withPartyId(APPLICANT_PARTY_ID)));

		starter.startFor(SLUG_RENEWAL, MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, entity);

		verify(processEventPublisherMock).publishStart(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "rakel-ekonomiskt-bistand-ateransokan",
			new ProcessStartVariables(APPLICANT_PARTY_ID, null, null, null, null));
	}

	@Test
	void startForWithoutPeriodMonth() {
		final var entity = household(2026, null);

		starter.startFor(SLUG_RENEWAL, MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, entity);

		verify(processEventPublisherMock).publishStart(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "rakel-ekonomiskt-bistand-ateransokan",
			new ProcessStartVariables(APPLICANT_PARTY_ID, CO_APPLICANT_PARTY_ID, null, null, null));
	}

	@Test
	void startForWithoutPersons() {
		starter.startFor(SLUG_RENEWAL, MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, FinancialAssistanceEntity.create().withErrandId(ERRAND_ID));

		verify(processEventPublisherMock).publishStart(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "rakel-ekonomiskt-bistand-ateransokan",
			new ProcessStartVariables(null, null, null, null, null));
	}

	@Test
	void startForAnErrandWithAStartAlreadyWritten() {
		when(processEventPublisherMock.hasStartEvent(ERRAND_ID)).thenReturn(true);

		starter.startFor(SLUG_RENEWAL, MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, household(2026, 6));

		verify(processEventPublisherMock, never()).publishStart(any(), any(), any(), any(), any());
	}

	@Test
	void startForPassesAFailureOn() {
		final var failure = new IllegalStateException("database down");
		doThrow(failure).when(processEventPublisherMock).publishStart(any(), any(), any(), any(), any());

		assertThatThrownBy(() -> starter.startFor(SLUG_RENEWAL, MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, household(2026, 6))).isSameAs(failure);
	}

	@Test
	void startForUnknownSlugStartsNoProcess() {
		starter.startFor("some-other-errand-type", MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, FinancialAssistanceEntity.create().withErrandId(ERRAND_ID));
		starter.startFor(null, MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, FinancialAssistanceEntity.create().withErrandId(ERRAND_ID));

		verifyNoInteractions(processEventPublisherMock);
	}

	@Test
	void processKey() {
		assertThat(FinancialAssistanceProcessStarter.processKey(SLUG_RENEWAL)).hasValue("rakel-ekonomiskt-bistand-ateransokan");
		assertThat(FinancialAssistanceProcessStarter.processKey("other")).isEmpty();
		assertThat(FinancialAssistanceProcessStarter.processKey(null)).isEmpty();
	}

	private static FinancialAssistanceEntity household(final Integer year, final Integer month) {
		return FinancialAssistanceEntity.create()
			.withErrandId(ERRAND_ID)
			.withPeriodYear(year)
			.withPeriodMonth(month)
			.withPersons(List.of(
				FaPerson.create().withRole("APPLICANT").withPartyId(APPLICANT_PARTY_ID),
				FaPerson.create().withRole("CO_APPLICANT").withPartyId(CO_APPLICANT_PARTY_ID)));
	}
}
