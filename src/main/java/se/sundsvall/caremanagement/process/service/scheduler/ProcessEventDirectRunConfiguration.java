package se.sundsvall.caremanagement.process.service.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
class ProcessEventDirectRunConfiguration {

	static final String PROCESS_EVENT_EXECUTOR = "processEventExecutor";

	private static final Logger LOG = LoggerFactory.getLogger(ProcessEventDirectRunConfiguration.class);

	@Bean(PROCESS_EVENT_EXECUTOR)
	ThreadPoolTaskExecutor processEventExecutor(final ProcessEventDirectRunProperties properties) {
		final var executor = new ThreadPoolTaskExecutor();
		executor.setThreadNamePrefix("process-event-");
		executor.setCorePoolSize(properties.corePoolSize());
		executor.setMaxPoolSize(properties.maxPoolSize());
		executor.setQueueCapacity(properties.queueCapacity());
		executor.setRejectedExecutionHandler((_, pool) -> LOG.warn(
			"Dropped a direct run of the process event relay, since all {} threads are busy and {} runs are waiting. The scheduled run delivers its events instead",
			pool.getMaximumPoolSize(), pool.getQueue().size()));
		return executor;
	}
}
