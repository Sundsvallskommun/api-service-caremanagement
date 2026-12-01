package se.sundsvall.caremanagement.process.api.model;

import com.google.code.beanmatchers.BeanMatchers;
import java.time.OffsetDateTime;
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

class ProcessActivityTest {

	private static final OffsetDateTime TIMESTAMP = OffsetDateTime.parse("2026-12-01T10:00:00Z");

	@BeforeAll
	static void setup() {
		BeanMatchers.registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		MatcherAssert.assertThat(ProcessActivity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(ProcessActivity.create()).hasAllNullFieldsOrProperties();
		assertThat(new ProcessActivity()).hasAllNullFieldsOrProperties();
	}

	@Test
	void testBuilderMethods() {
		final var bean = ProcessActivity.create()
			.withId("id")
			.withProcessInstanceId("processInstanceId")
			.withActivityType("activityType")
			.withActivityId("activityId")
			.withActivityName("activityName")
			.withSeverity("WARN")
			.withMessage("message")
			.withErrorCode("errorCode")
			.withOccurredAt(TIMESTAMP)
			.withCreated(TIMESTAMP.plusSeconds(1));

		assertThat(bean).hasNoNullFieldsOrProperties();
		assertThat(bean.getId()).isEqualTo("id");
		assertThat(bean.getProcessInstanceId()).isEqualTo("processInstanceId");
		assertThat(bean.getActivityType()).isEqualTo("activityType");
		assertThat(bean.getActivityId()).isEqualTo("activityId");
		assertThat(bean.getActivityName()).isEqualTo("activityName");
		assertThat(bean.getSeverity()).isEqualTo("WARN");
		assertThat(bean.getMessage()).isEqualTo("message");
		assertThat(bean.getErrorCode()).isEqualTo("errorCode");
		assertThat(bean.getOccurredAt()).isEqualTo(TIMESTAMP);
		assertThat(bean.getCreated()).isEqualTo(TIMESTAMP.plusSeconds(1));
	}
}
