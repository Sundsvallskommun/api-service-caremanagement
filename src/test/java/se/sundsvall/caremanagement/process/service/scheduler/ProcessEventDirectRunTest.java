package se.sundsvall.caremanagement.process.service.scheduler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import se.sundsvall.caremanagement.process.integration.pwdrakel.PwDrakelUnavailableException;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class ProcessEventDirectRunTest {

	private static final ProcessEventDirectRunProperties ENABLED = new ProcessEventDirectRunProperties(true, 1, 1, 1);
	private static final ProcessEventDirectRunProperties DISABLED = new ProcessEventDirectRunProperties(false, 1, 1, 1);

	@Mock
	private ProcessEventRelay relayMock;

	@Mock
	private TaskExecutor executorMock;

	@Test
	void relayAfterCommitRelaysTheErrand() {
		new ProcessEventDirectRun(relayMock, new SyncTaskExecutor(), ENABLED).relayAfterCommit("errand");

		verify(relayMock).relayErrand("errand");
	}

	@Test
	void relayAfterCommitWhenDisabled() {
		new ProcessEventDirectRun(relayMock, executorMock, DISABLED).relayAfterCommit("errand");

		verifyNoInteractions(executorMock, relayMock);
	}

	@Test
	void relayAfterCommitKeepsAnUnreachablePwDrakelToItself() {
		doThrow(new PwDrakelUnavailableException(false, new IllegalStateException("down"))).when(relayMock).relayErrand("errand");
		final var directRun = new ProcessEventDirectRun(relayMock, new SyncTaskExecutor(), ENABLED);

		assertThatNoException().isThrownBy(() -> directRun.relayAfterCommit("errand"));
	}

	@Test
	void relayAfterCommitKeepsAnyFailureToItself() {
		doThrow(new IllegalStateException("database down")).when(relayMock).relayErrand("errand");
		final var directRun = new ProcessEventDirectRun(relayMock, new SyncTaskExecutor(), ENABLED);

		assertThatNoException().isThrownBy(() -> directRun.relayAfterCommit("errand"));
	}
}
