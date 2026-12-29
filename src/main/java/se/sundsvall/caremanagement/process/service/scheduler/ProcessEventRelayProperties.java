package se.sundsvall.caremanagement.process.service.scheduler;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "scheduler.process-event")
public record ProcessEventRelayProperties(
	@DefaultValue("200") int batchSize,
	@DefaultValue("PT5S") Duration transactionBuffer,
	@DefaultValue("P30D") Duration maxAge,
	@DefaultValue("PT15M") Duration unhealthyAfter,
	@DefaultValue("PT24H") Duration conflictMaxAge) {
}
