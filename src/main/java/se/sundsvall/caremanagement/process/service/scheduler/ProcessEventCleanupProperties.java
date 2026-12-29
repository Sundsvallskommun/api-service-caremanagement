package se.sundsvall.caremanagement.process.service.scheduler;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

// deliveredRetention must outlast the process start retry's max age, which reads a start row, delivered or not,
// as already asked for.
@ConfigurationProperties(prefix = "scheduler.process-cleanup")
public record ProcessEventCleanupProperties(
	@DefaultValue("1000") int batchSize,
	@DefaultValue("P8D") Duration deliveredRetention,
	@DefaultValue("P365D") Duration activityRetention) {
}
