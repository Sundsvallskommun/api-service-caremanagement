package se.sundsvall.caremanagement.process.service.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import se.sundsvall.dept44.scheduling.Dept44Scheduled;
import se.sundsvall.dept44.scheduling.health.Dept44HealthUtility;

@Component
class ProcessEventScheduler {

	private static final Logger LOG = LoggerFactory.getLogger(ProcessEventScheduler.class);

	private final ProcessEventRelay relay;
	private final ProcessEventCleanup cleanup;
	private final Dept44HealthUtility healthUtility;
	private final String relayJobName;

	ProcessEventScheduler(final ProcessEventRelay relay, final ProcessEventCleanup cleanup, final Dept44HealthUtility healthUtility,
		@Value("${scheduler.process-event.name}") final String relayJobName) {
		this.relay = relay;
		this.cleanup = cleanup;
		this.healthUtility = healthUtility;
		this.relayJobName = relayJobName;
	}

	@Dept44Scheduled(cron = "${scheduler.process-event.cron}",
		name = "${scheduler.process-event.name}",
		lockAtMostFor = "${scheduler.process-event.shedlock-lock-at-most-for}",
		maximumExecutionTime = "${scheduler.process-event.maximum-execution-time}")
	void relay() {
		relay.relay();
		relay.findHealthFault().ifPresent(fault -> {
			LOG.warn("The process event relay is unhealthy: {}", fault);
			healthUtility.setHealthIndicatorUnhealthy(relayJobName, fault);
		});
	}

	@Dept44Scheduled(cron = "${scheduler.process-cleanup.cron}",
		name = "${scheduler.process-cleanup.name}",
		lockAtMostFor = "${scheduler.process-cleanup.shedlock-lock-at-most-for}",
		maximumExecutionTime = "${scheduler.process-cleanup.maximum-execution-time}")
	void cleanUp() {
		LOG.info("The process event cleanup removed {} delivered events", cleanup.removeDelivered());
		LOG.info("The process event cleanup removed {} expired process activities", cleanup.removeExpiredActivities());
	}
}
