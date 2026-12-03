package se.sundsvall.caremanagement.process.service.scheduler;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import se.sundsvall.caremanagement.Application;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = Application.class)
@ActiveProfiles("junit")
class ProcessEventPropertiesTest {

	@Autowired
	private ProcessEventRelayProperties relayProperties;

	@Autowired
	private ProcessEventCleanupProperties cleanupProperties;

	@Autowired
	private ProcessEventDirectRunProperties directRunProperties;

	@Test
	void properties() {
		assertThat(relayProperties).isEqualTo(new ProcessEventRelayProperties(200, Duration.ofSeconds(5), Duration.ofDays(30), Duration.ofMinutes(15), Duration.ofHours(24)));
		assertThat(cleanupProperties).isEqualTo(new ProcessEventCleanupProperties(1000, Duration.ofDays(8), Duration.ofDays(365)));
		assertThat(directRunProperties).isEqualTo(new ProcessEventDirectRunProperties(false, 2, 4, 500));
	}
}
