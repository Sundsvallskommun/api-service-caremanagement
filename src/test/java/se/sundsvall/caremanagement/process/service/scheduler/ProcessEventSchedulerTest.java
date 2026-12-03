package se.sundsvall.caremanagement.process.service.scheduler;

import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.dept44.scheduling.health.Dept44HealthUtility;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcessEventSchedulerTest {

	@Mock
	private ProcessEventRelay relayMock;

	@Mock
	private ProcessEventCleanup cleanupMock;

	@Mock
	private Dept44HealthUtility healthUtilityMock;

	private ProcessEventScheduler scheduler;

	@BeforeEach
	void setUp() {
		scheduler = new ProcessEventScheduler(relayMock, cleanupMock, healthUtilityMock, "process-event-relay");
	}

	@Test
	void relayWhenHealthy() {
		when(relayMock.findHealthFault()).thenReturn(Optional.empty());

		scheduler.relay();

		verify(relayMock).relay();
		verifyNoInteractions(healthUtilityMock);
	}

	@Test
	void relayReportsAFault() {
		when(relayMock.findHealthFault()).thenReturn(Optional.of("too old"));

		scheduler.relay();

		verify(healthUtilityMock).setHealthIndicatorUnhealthy("process-event-relay", "too old");
	}

	@Test
	void cleanUp() {
		scheduler.cleanUp();

		verify(cleanupMock).removeDelivered();
		verify(cleanupMock).removeExpiredActivities();
	}
}
