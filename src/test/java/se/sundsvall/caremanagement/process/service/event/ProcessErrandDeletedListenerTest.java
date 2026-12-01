package se.sundsvall.caremanagement.process.service.event;

import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.core.service.event.ErrandDeleted;
import se.sundsvall.caremanagement.process.integration.db.ProcessEventOutboxRepository;
import se.sundsvall.caremanagement.process.service.ProcessEventPublisher;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcessErrandDeletedListenerTest {

	private static final ErrandDeleted EVENT = new ErrandDeleted("e1", "type", "2281", "MY_NAMESPACE", "user", OffsetDateTime.parse("2026-12-01T12:00:00Z"));

	@Mock
	private ProcessEventOutboxRepository outboxRepositoryMock;

	@Mock
	private ProcessEventPublisher processEventPublisherMock;

	@InjectMocks
	private ProcessErrandDeletedListener listener;

	@Test
	void reportDeletionOfAnErrandPwDrakelStarted() {
		when(outboxRepositoryMock.existsByErrandIdAndEventTypeAndDeliveredAtIsNotNull("e1", "CREATE")).thenReturn(true);

		listener.reportDeletion(EVENT);

		final InOrder order = inOrder(outboxRepositoryMock, processEventPublisherMock);
		order.verify(outboxRepositoryMock).deleteByErrandIdAndDeliveredAtIsNull("e1");
		order.verify(processEventPublisherMock).publishDeletion("2281", "MY_NAMESPACE", "e1");
	}

	@Test
	void reportDeletionOfAnErrandPwDrakelNeverStarted() {
		listener.reportDeletion(EVENT);

		verify(outboxRepositoryMock).deleteByErrandIdAndDeliveredAtIsNull("e1");
		verify(outboxRepositoryMock).existsByErrandIdAndEventTypeAndDeliveredAtIsNotNull("e1", "CREATE");
		verifyNoInteractions(processEventPublisherMock);
	}
}
