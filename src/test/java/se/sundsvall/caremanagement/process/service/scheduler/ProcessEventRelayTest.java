package se.sundsvall.caremanagement.process.service.scheduler;

import generated.se.sundsvall.pwdrakel.ErrandEvent;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.PlatformTransactionManager;
import se.sundsvall.caremanagement.process.integration.db.ProcessEventOutboxRepository;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessEventOutboxEntity;
import se.sundsvall.caremanagement.process.integration.pwdrakel.PwDrakelIntegration;
import se.sundsvall.caremanagement.process.integration.pwdrakel.PwDrakelUnavailableException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcessEventRelayTest {

	private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-01T10:00:00+01:00");
	private static final OffsetDateTime BUFFERED_BEFORE = NOW.minusSeconds(5);
	private static final OffsetDateTime AGED_OUT_BEFORE = NOW.minusDays(30);
	private static final Clock CLOCK = Clock.fixed(Instant.from(NOW), ZoneId.of("Europe/Stockholm"));
	private static final ProcessEventRelayProperties PROPERTIES = properties(10);

	@Mock
	private ProcessEventOutboxRepository outboxRepositoryMock;

	@Mock
	private PwDrakelIntegration pwDrakelIntegrationMock;

	@Mock
	private PlatformTransactionManager transactionManagerMock;

	private ProcessEventRelay relay;

	@BeforeEach
	void setUp() {
		relay = new ProcessEventRelay(outboxRepositoryMock, pwDrakelIntegrationMock, PROPERTIES, transactionManagerMock, CLOCK);
	}

	@Test
	void relayDeliversEachErrandsRowsOldestFirst() {
		final var a1 = row("a1", "errand-a", 1);
		final var a2 = row("a2", "errand-a", 2);
		final var b1 = row("b1", "errand-b", 3);
		stubWaitingRows(a1, a2, b1);
		when(outboxRepositoryMock.findByIdInAndDeliveredAtIsNull(List.of("a1", "a2"))).thenReturn(List.of(a2, a1));
		when(outboxRepositoryMock.findByIdInAndDeliveredAtIsNull(List.of("b1"))).thenReturn(List.of(b1));

		relay.relay();

		final var events = ArgumentCaptor.forClass(ErrandEvent.class);
		verify(pwDrakelIntegrationMock, times(3)).sendErrandEvent(eq("2281"), eq("FINANCIAL_ASSISTANCE"), events.capture());
		assertThat(events.getAllValues()).extracting(ErrandEvent::getEventId).containsExactly("a1", "a2", "b1");
		assertThat(List.of(a1, a2, b1)).allSatisfy(row -> assertThat(row.getDeliveredAt()).isNotNull());
	}

	@Test
	void relayLeavesAFailedErrandForTheNextRunAndGoesOn() {
		final var a1 = row("a1", "errand-a", 1);
		final var a2 = row("a2", "errand-a", 2);
		final var b1 = row("b1", "errand-b", 3);
		relay = new ProcessEventRelay(outboxRepositoryMock, pwDrakelIntegrationMock, properties(3), transactionManagerMock, CLOCK);
		stubWaitingRows(a1, a2, b1);
		when(outboxRepositoryMock.findByIdInAndDeliveredAtIsNull(List.of("a1", "a2"))).thenReturn(List.of(a1, a2));
		when(outboxRepositoryMock.findByIdInAndDeliveredAtIsNull(List.of("b1"))).thenReturn(List.of(b1));
		doNothing()
			.doThrow(new PwDrakelUnavailableException(false, new IllegalStateException("502")))
			.doNothing()
			.when(pwDrakelIntegrationMock).sendErrandEvent(any(), any(), any());

		relay.relay();

		assertThat(a1.getDeliveredAt()).isNotNull();
		assertThat(a2.getDeliveredAt()).isNull();
		assertThat(b1.getDeliveredAt()).isNotNull();
	}

	@Test
	void relayLeavesARecentConflictAndTheErrandsLaterRowsForTheNextRun() {
		final var a1 = row("a1", "errand-a", 1);
		final var a2 = row("a2", "errand-a", 2);
		stubWaitingRows(a1, a2);
		when(outboxRepositoryMock.findByIdInAndDeliveredAtIsNull(List.of("a1", "a2"))).thenReturn(List.of(a1, a2));
		doThrow(conflict()).when(pwDrakelIntegrationMock).sendErrandEvent(any(), any(), any());

		relay.relay();

		verify(pwDrakelIntegrationMock).sendErrandEvent(any(), any(), any());
		assertThat(a1.getDeliveredAt()).isNull();
		assertThat(a2.getDeliveredAt()).isNull();
	}

	@Test
	void relayGivesUpAConflictOlderThanTheConflictMaxAgeAndGoesOn() {
		final var a1 = row("a1", "errand-a", 1).withCreated(NOW.minusHours(25));
		final var a2 = row("a2", "errand-a", 2);
		stubWaitingRows(a1, a2);
		when(outboxRepositoryMock.findByIdInAndDeliveredAtIsNull(List.of("a1", "a2"))).thenReturn(List.of(a1, a2));
		doThrow(conflict())
			.doNothing()
			.when(pwDrakelIntegrationMock).sendErrandEvent(any(), any(), any());

		relay.relay();

		verify(pwDrakelIntegrationMock, times(2)).sendErrandEvent(any(), any(), any());
		assertThat(a1.getDeliveredAt()).isNotNull();
		assertThat(a2.getDeliveredAt()).isNotNull();
	}

	@Test
	void relayKeepsAnOldRowThatFailedOtherwiseThanByConflict() {
		final var a1 = row("a1", "errand-a", 1).withCreated(NOW.minusHours(25));
		stubWaitingRows(a1);
		when(outboxRepositoryMock.findByIdInAndDeliveredAtIsNull(List.of("a1"))).thenReturn(List.of(a1));
		doThrow(new PwDrakelUnavailableException(false, new IllegalStateException("502"))).when(pwDrakelIntegrationMock).sendErrandEvent(any(), any(), any());

		relay.relay();

		assertThat(a1.getDeliveredAt()).isNull();
	}

	@Test
	void relayLooksAgainWithoutTheFailedErrandsWhileTheBatchIsFull() {
		final var a1 = row("a1", "errand-a", 1);
		final var a2 = row("a2", "errand-a", 2);
		final var b1 = row("b1", "errand-b", 3);
		relay = new ProcessEventRelay(outboxRepositoryMock, pwDrakelIntegrationMock, properties(2), transactionManagerMock, CLOCK);
		stubWaitingRows(a1, a2);
		when(outboxRepositoryMock.findByIdInAndDeliveredAtIsNull(List.of("a1", "a2"))).thenReturn(List.of(a1, a2));
		when(outboxRepositoryMock.findByDeliveredAtIsNullAndCreatedBeforeAndErrandIdNotIn(any(), eq(Set.of("errand-a")), any(Pageable.class))).thenReturn(List.of(b1));
		when(outboxRepositoryMock.findByIdInAndDeliveredAtIsNull(List.of("b1"))).thenReturn(List.of(b1));
		doThrow(new PwDrakelUnavailableException(false, new IllegalStateException("502")))
			.doNothing()
			.when(pwDrakelIntegrationMock).sendErrandEvent(any(), any(), any());

		relay.relay();

		assertThat(a1.getDeliveredAt()).isNull();
		assertThat(a2.getDeliveredAt()).isNull();
		assertThat(b1.getDeliveredAt()).isNotNull();
	}

	@Test
	void relayStopsWhenTheCircuitBreakerIsOpen() {
		final var a1 = row("a1", "errand-a", 1);
		final var b1 = row("b1", "errand-b", 2);
		stubWaitingRows(a1, b1);
		when(outboxRepositoryMock.findByIdInAndDeliveredAtIsNull(List.of("a1"))).thenReturn(List.of(a1));
		doThrow(new PwDrakelUnavailableException(true, CallNotPermittedException.createCallNotPermittedException(CircuitBreaker.ofDefaults("pw-drakel"))))
			.when(pwDrakelIntegrationMock).sendErrandEvent(any(), any(), any());

		relay.relay();

		verify(outboxRepositoryMock, never()).findByIdInAndDeliveredAtIsNull(List.of("b1"));
		assertThat(a1.getDeliveredAt()).isNull();
	}

	@Test
	void relayLeavesAnErrandWhoseDeliveryCannotBeReadForTheNextRun() {
		final var a1 = row("a1", "errand-a", 1);
		final var b1 = row("b1", "errand-b", 2);
		stubWaitingRows(a1, b1);
		when(outboxRepositoryMock.findByIdInAndDeliveredAtIsNull(List.of("a1"))).thenThrow(new IllegalStateException("lock wait timeout"));
		when(outboxRepositoryMock.findByIdInAndDeliveredAtIsNull(List.of("b1"))).thenReturn(List.of(b1));

		relay.relay();

		assertThat(b1.getDeliveredAt()).isNotNull();
	}

	@Test
	void relayDropsRowsOlderThanTheMaxAge() {
		final var old = row("old", "errand-a", 1);
		when(outboxRepositoryMock.findByDeliveredAtIsNullAndCreatedBefore(eq(AGED_OUT_BEFORE), argThat(page -> page.getPageSize() == 10 && page.getSort().isSorted())))
			.thenReturn(List.of(old));
		when(outboxRepositoryMock.findByDeliveredAtIsNullAndCreatedBefore(eq(BUFFERED_BEFORE), any(Pageable.class))).thenReturn(List.of());
		when(outboxRepositoryMock.findByIdInAndDeliveredAtIsNull(List.of("old"))).thenReturn(List.of(old));

		relay.relay();

		verify(outboxRepositoryMock).deleteAllByIdInBatch(List.of("old"));
		verify(pwDrakelIntegrationMock, never()).sendErrandEvent(any(), any(), any());
	}

	@Test
	void relayErrandDeliversTheErrandsRows() {
		final var a1 = row("a1", "errand-a", 1);
		when(outboxRepositoryMock.findByErrandIdAndDeliveredAtIsNullAndCreatedAfterOrderByCreatedAscIdAsc(eq("errand-a"), any(), any(Pageable.class))).thenReturn(List.of(a1));
		when(outboxRepositoryMock.findByIdInAndDeliveredAtIsNull(List.of("a1"))).thenReturn(List.of(a1));

		relay.relayErrand("errand-a");

		verify(pwDrakelIntegrationMock).sendErrandEvent(any(), any(), any());
		assertThat(a1.getDeliveredAt()).isNotNull();
	}

	@Test
	void relayErrandWithNothingWaiting() {
		when(outboxRepositoryMock.findByErrandIdAndDeliveredAtIsNullAndCreatedAfterOrderByCreatedAscIdAsc(eq("errand-a"), any(), any(Pageable.class))).thenReturn(List.of());

		relay.relayErrand("errand-a");

		verify(outboxRepositoryMock, never()).findByIdInAndDeliveredAtIsNull(anyCollection());
	}

	@Test
	void relayErrandThrowsWhatStoppedTheDelivery() {
		final var a1 = row("a1", "errand-a", 1);
		final var failure = new PwDrakelUnavailableException(false, new IllegalStateException("timeout"));
		when(outboxRepositoryMock.findByErrandIdAndDeliveredAtIsNullAndCreatedAfterOrderByCreatedAscIdAsc(eq("errand-a"), any(), any(Pageable.class))).thenReturn(List.of(a1));
		when(outboxRepositoryMock.findByIdInAndDeliveredAtIsNull(List.of("a1"))).thenReturn(List.of(a1));
		doThrow(failure).when(pwDrakelIntegrationMock).sendErrandEvent(any(), any(), any());

		assertThatThrownBy(() -> relay.relayErrand("errand-a")).isSameAs(failure);
		assertThat(a1.getDeliveredAt()).isNull();
	}

	@Test
	void findHealthFaultWhenTheOldestRowIsTooOld() {
		when(outboxRepositoryMock.findFirstByDeliveredAtIsNullOrderByCreatedAsc()).thenReturn(Optional.of(row("a1", "errand-a", 0).withCreated(NOW.minusMinutes(16))));

		assertThat(relay.findHealthFault()).hasValueSatisfying(fault -> assertThat(fault).contains("more than PT15M ago"));
	}

	@Test
	void findHealthFaultWhenHealthy() {
		when(outboxRepositoryMock.findFirstByDeliveredAtIsNullOrderByCreatedAsc()).thenReturn(Optional.of(row("a1", "errand-a", 0).withCreated(NOW.minusMinutes(14))));
		assertThat(relay.findHealthFault()).isEmpty();

		when(outboxRepositoryMock.findFirstByDeliveredAtIsNullOrderByCreatedAsc()).thenReturn(Optional.empty());
		assertThat(relay.findHealthFault()).isEmpty();
	}

	@Test
	void relayAsksForTheBatchSizeOldestFirst() {
		stubWaitingRows();

		relay.relay();

		verify(outboxRepositoryMock).findByDeliveredAtIsNullAndCreatedBefore(eq(BUFFERED_BEFORE), argThat(page -> page.getPageSize() == 10 && page.getSort().isSorted()));
	}

	private void stubWaitingRows(final ProcessEventOutboxEntity... rows) {
		when(outboxRepositoryMock.findByDeliveredAtIsNullAndCreatedBefore(eq(AGED_OUT_BEFORE), any(Pageable.class))).thenReturn(List.of());
		when(outboxRepositoryMock.findByDeliveredAtIsNullAndCreatedBefore(eq(BUFFERED_BEFORE), any(Pageable.class))).thenReturn(List.of(rows));
	}

	private static PwDrakelUnavailableException conflict() {
		return new PwDrakelUnavailableException(false, true, new IllegalStateException("409"));
	}

	private static ProcessEventRelayProperties properties(final int batchSize) {
		return new ProcessEventRelayProperties(batchSize, Duration.ofSeconds(5), Duration.ofDays(30), Duration.ofMinutes(15), Duration.ofHours(24));
	}

	private static ProcessEventOutboxEntity row(final String id, final String errandId, final int minutesAfter) {
		return ProcessEventOutboxEntity.create()
			.withId(id)
			.withErrandId(errandId)
			.withMunicipalityId("2281")
			.withNamespace("FINANCIAL_ASSISTANCE")
			.withEventType("UPDATE")
			.withEventSubType("WITHDRAWN")
			.withStartAllowed(false)
			.withCreated(NOW.minusHours(1).plusMinutes(minutesAfter));
	}
}
