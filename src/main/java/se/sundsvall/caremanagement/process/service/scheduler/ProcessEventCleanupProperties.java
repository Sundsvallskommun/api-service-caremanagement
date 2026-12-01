package se.sundsvall.caremanagement.process.service.scheduler;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param batchSize          the most rows removed per delete
 * @param deliveredRetention how long a delivered row is kept. Longer than the process start retry's max age, which
 *                           reads a delivered start as asked for
 * @param activityRetention  how long a process activity is kept
 */
@ConfigurationProperties(prefix = "scheduler.process-cleanup")
public record ProcessEventCleanupProperties(
	@DefaultValue("1000") int batchSize,
	@DefaultValue("P8D") Duration deliveredRetention,
	@DefaultValue("P365D") Duration activityRetention) {
}
