package se.sundsvall.caremanagement.process.service.scheduler;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessActivityRepository;
import se.sundsvall.caremanagement.process.integration.db.ProcessEventOutboxRepository;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessActivityEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessEventOutboxEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcessEventCleanupTest {

	private static final Instant NOW = Instant.parse("2026-12-01T02:30:00Z");

	@Mock
	private ProcessEventOutboxRepository outboxRepositoryMock;

	@Mock
	private ErrandProcessActivityRepository activityRepositoryMock;

	private ProcessEventCleanup cleanup;

	@BeforeEach
	void setUp() {
		cleanup = new ProcessEventCleanup(outboxRepositoryMock, activityRepositoryMock, new ProcessEventCleanupProperties(2, Duration.ofDays(1), Duration.ofDays(365)),
			Clock.fixed(NOW, ZoneId.of("UTC")));
	}

	@Test
	void removeDeliveredPagesThroughUntilABatchComesBackShort() {
		final var dayAgo = OffsetDateTime.ofInstant(NOW, ZoneId.of("UTC")).minusDays(1);
		when(outboxRepositoryMock.findByDeliveredAtBefore(argThat(moment -> moment.isEqual(dayAgo)), eq(PageRequest.of(0, 2))))
			.thenReturn(List.of(row("1"), row("2")), List.of(row("3")));

		assertThat(cleanup.removeDelivered()).isEqualTo(3);

		verify(outboxRepositoryMock).deleteAllByIdInBatch(List.of("1", "2"));
		verify(outboxRepositoryMock).deleteAllByIdInBatch(List.of("3"));
		verifyNoInteractions(activityRepositoryMock);
	}

	@Test
	void removeExpiredActivitiesPagesThroughUntilABatchComesBackShort() {
		final var yearAgo = OffsetDateTime.ofInstant(NOW, ZoneId.of("UTC")).minusDays(365);
		when(activityRepositoryMock.findByCreatedBefore(argThat(moment -> moment.isEqual(yearAgo)), eq(PageRequest.of(0, 2))))
			.thenReturn(List.of(activity("1"), activity("2")), List.of());

		assertThat(cleanup.removeExpiredActivities()).isEqualTo(2);

		verify(activityRepositoryMock).deleteAllByIdInBatch(List.of("1", "2"));
		verify(activityRepositoryMock).deleteAllByIdInBatch(List.of());
		verifyNoInteractions(outboxRepositoryMock);
	}

	private static ProcessEventOutboxEntity row(final String id) {
		return ProcessEventOutboxEntity.create().withId(id);
	}

	private static ErrandProcessActivityEntity activity(final String id) {
		return ErrandProcessActivityEntity.create().withId(id);
	}
}
