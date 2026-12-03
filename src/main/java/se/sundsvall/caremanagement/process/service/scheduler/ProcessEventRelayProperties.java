package se.sundsvall.caremanagement.process.service.scheduler;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * @param batchSize         the most rows one run delivers
 * @param transactionBuffer how old a row must be before a scheduled run takes it, leaving rows of a transaction still
 *                          committing alone
 * @param maxAge            how long a row is tried before it is dropped
 * @param unhealthyAfter    how old the oldest waiting row may be before the relay reports itself unhealthy
 * @param conflictMaxAge    how long a row pw-drakel answers 409 is tried before it is given up and the errand's later
 *                          rows go on
 */
@ConfigurationProperties(prefix = "scheduler.process-event")
public record ProcessEventRelayProperties(
	@DefaultValue("200") int batchSize,
	@DefaultValue("PT5S") Duration transactionBuffer,
	@DefaultValue("P30D") Duration maxAge,
	@DefaultValue("PT15M") Duration unhealthyAfter,
	@DefaultValue("PT24H") Duration conflictMaxAge) {
}
