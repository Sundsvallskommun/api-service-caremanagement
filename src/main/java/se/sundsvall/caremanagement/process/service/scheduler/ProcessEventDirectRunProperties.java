package se.sundsvall.caremanagement.process.service.scheduler;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "process-event.direct-run")
public record ProcessEventDirectRunProperties(
	@DefaultValue("true") boolean enabled,
	@DefaultValue("2") int corePoolSize,
	@DefaultValue("4") int maxPoolSize,
	@DefaultValue("500") int queueCapacity) {
}
