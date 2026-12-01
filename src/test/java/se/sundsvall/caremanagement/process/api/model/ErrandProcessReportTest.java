package se.sundsvall.caremanagement.process.api.model;

import com.google.code.beanmatchers.BeanMatchers;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Random;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToString;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static java.time.OffsetDateTime.now;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.allOf;

class ErrandProcessReportTest {

	private static final OffsetDateTime TIMESTAMP = OffsetDateTime.parse("2026-12-01T10:00:00Z");

	@BeforeAll
	static void setup() {
		BeanMatchers.registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		MatcherAssert.assertThat(ErrandProcessReport.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(ErrandProcessReport.create()).hasAllNullFieldsOrProperties();
		assertThat(new ErrandProcessReport()).hasAllNullFieldsOrProperties();
	}

	@Test
	void testBuilderMethods() {
		final var error = ProcessError.create().withCode("INCIDENT");
		final var activities = List.of(ProcessActivity.create().withActivityType("PHASE"));
		final var signals = List.of(ProcessSignal.create().withName("name"));
		final var bean = ErrandProcessReport.create()
			.withProcessService("pw-drakel")
			.withProcessKey("processKey")
			.withProcessInstanceId("processInstanceId")
			.withProcessStatus("RUNNING")
			.withCurrentActivityId("currentActivityId")
			.withCurrentActivityName("currentActivityName")
			.withExternalTaskId("externalTaskId")
			.withErrandVersion(7L)
			.withStarted(TIMESTAMP)
			.withError(error)
			.withActivities(activities)
			.withAwaitingSignals(signals);

		assertThat(bean).hasNoNullFieldsOrProperties();
		assertThat(bean.getProcessService()).isEqualTo("pw-drakel");
		assertThat(bean.getProcessKey()).isEqualTo("processKey");
		assertThat(bean.getProcessInstanceId()).isEqualTo("processInstanceId");
		assertThat(bean.getProcessStatus()).isEqualTo("RUNNING");
		assertThat(bean.getCurrentActivityId()).isEqualTo("currentActivityId");
		assertThat(bean.getCurrentActivityName()).isEqualTo("currentActivityName");
		assertThat(bean.getExternalTaskId()).isEqualTo("externalTaskId");
		assertThat(bean.getErrandVersion()).isEqualTo(7L);
		assertThat(bean.getStarted()).isEqualTo(TIMESTAMP);
		assertThat(bean.getError()).isEqualTo(error);
		assertThat(bean.getActivities()).isEqualTo(activities);
		assertThat(bean.getAwaitingSignals()).isEqualTo(signals);
	}
}
