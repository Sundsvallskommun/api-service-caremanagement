package se.sundsvall.caremanagement.process.service.scheduler;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param batchSize          the most rows removed per delete
 * @param deliveredRetention how long a delivered row is kept, so a double delivery can still be traced
 */
@ConfigurationProperties(prefix = "scheduler.process-cleanup")
public record ProcessEventCleanupProperties(
	@DefaultValue("1000") int batchSize,
	@DefaultValue("P1D") Duration deliveredRetention) {
}
