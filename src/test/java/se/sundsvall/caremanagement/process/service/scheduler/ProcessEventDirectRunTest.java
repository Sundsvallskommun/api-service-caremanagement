package se.sundsvall.caremanagement.process.service.scheduler;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.core.task.TaskExecutor;
import se.sundsvall.caremanagement.process.integration.pwdrakel.PwDrakelUnavailableException;
import se.sundsvall.caremanagement.process.service.ProcessEventWritten;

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
	void onProcessEventWrittenRelaysTheErrand() {
		new ProcessEventDirectRun(relayMock, new SyncTaskExecutor(), ENABLED).onProcessEventWritten(new ProcessEventWritten("errand"));

		verify(relayMock).relayErrand("errand");
	}

	@Test
	void onProcessEventWrittenWhenDisabled() {
		new ProcessEventDirectRun(relayMock, executorMock, DISABLED).onProcessEventWritten(new ProcessEventWritten("errand"));

		verifyNoInteractions(executorMock, relayMock);
	}

	@Test
	void onProcessEventWrittenKeepsAnUnreachablePwDrakelToItself() {
		doThrow(new PwDrakelUnavailableException(false, new IllegalStateException("down"))).when(relayMock).relayErrand("errand");
		final var directRun = new ProcessEventDirectRun(relayMock, new SyncTaskExecutor(), ENABLED);

		assertThatNoException().isThrownBy(() -> directRun.onProcessEventWritten(new ProcessEventWritten("errand")));
	}

	@Test
	void onProcessEventWrittenKeepsAnyFailureToItself() {
		doThrow(new IllegalStateException("database down")).when(relayMock).relayErrand("errand");
		final var directRun = new ProcessEventDirectRun(relayMock, new SyncTaskExecutor(), ENABLED);

		assertThatNoException().isThrownBy(() -> directRun.onProcessEventWritten(new ProcessEventWritten("errand")));
	}
}
