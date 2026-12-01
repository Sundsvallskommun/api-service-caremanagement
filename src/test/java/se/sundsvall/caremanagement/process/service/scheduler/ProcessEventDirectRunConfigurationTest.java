package se.sundsvall.caremanagement.process.service.scheduler;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

class ProcessEventDirectRunConfigurationTest {

	@Test
	void processEventExecutor() throws InterruptedException {
		final var executor = new ProcessEventDirectRunConfiguration().processEventExecutor(new ProcessEventDirectRunProperties(true, 1, 1, 1));
		executor.initialize();
		final var release = new CountDownLatch(1);
		try {
			assertThat(executor.getCorePoolSize()).isEqualTo(1);
			assertThat(executor.getMaxPoolSize()).isEqualTo(1);
			assertThat(executor.getQueueCapacity()).isEqualTo(1);
			assertThat(executor.getThreadNamePrefix()).isEqualTo("process-event-");

			executor.execute(() -> awaitQuietly(release));
			executor.execute(() -> awaitQuietly(release));

			assertThatNoException().isThrownBy(() -> executor.execute(() -> {}));
		} finally {
			release.countDown();
			executor.shutdown();
		}
	}

	private static void awaitQuietly(final CountDownLatch latch) {
		try {
			latch.await(5, TimeUnit.SECONDS);
		} catch (final InterruptedException _) {
			Thread.currentThread().interrupt();
		}
	}
}
