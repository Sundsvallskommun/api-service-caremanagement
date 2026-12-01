package se.sundsvall.caremanagement.process.service.scheduler;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import se.sundsvall.caremanagement.Application;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = Application.class)
@ActiveProfiles("junit")
class ProcessEventExecutorContextTest {

	@Autowired
	private ApplicationContext applicationContext;

	@Test
	void theProcessEventExecutorLeavesBootsTaskExecutorInPlace() {
		assertThat(applicationContext.containsBean("applicationTaskExecutor")).isTrue();
		assertThat(applicationContext.containsBean(ProcessEventDirectRunConfiguration.PROCESS_EVENT_EXECUTOR)).isTrue();
	}
}
