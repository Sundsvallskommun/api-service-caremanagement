package se.sundsvall.caremanagement.process.integration.db.model;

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
import static java.time.temporal.ChronoUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.CoreMatchers.allOf;
import static se.sundsvall.caremanagement.process.integration.db.model.ActivitySeverity.WARN;

class ErrandProcessActivityEntityTest {

	private static final OffsetDateTime TIMESTAMP = OffsetDateTime.parse("2026-12-01T10:00:00Z");

	@BeforeAll
	static void setup() {
		BeanMatchers.registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		MatcherAssert.assertThat(ErrandProcessActivityEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var entity = ErrandProcessActivityEntity.create()
			.withId("id")
			.withErrandProcessId("errandProcessId")
			.withErrandId("errandId")
			.withExternalTaskId("externalTaskId")
			.withActivityType("activityType")
			.withActivityId("activityId")
			.withActivityName("activityName")
			.withSeverity(WARN)
			.withMessage("message")
			.withErrorCode("errorCode")
			.withOccurredAt(TIMESTAMP)
			.withCreated(TIMESTAMP.plusDays(1));

		assertThat(entity).hasNoNullFieldsOrProperties();
		assertThat(entity.getId()).isEqualTo("id");
		assertThat(entity.getErrandProcessId()).isEqualTo("errandProcessId");
		assertThat(entity.getErrandId()).isEqualTo("errandId");
		assertThat(entity.getExternalTaskId()).isEqualTo("externalTaskId");
		assertThat(entity.getActivityType()).isEqualTo("activityType");
		assertThat(entity.getActivityId()).isEqualTo("activityId");
		assertThat(entity.getActivityName()).isEqualTo("activityName");
		assertThat(entity.getSeverity()).isEqualTo(WARN);
		assertThat(entity.getMessage()).isEqualTo("message");
		assertThat(entity.getErrorCode()).isEqualTo("errorCode");
		assertThat(entity.getOccurredAt()).isEqualTo(TIMESTAMP);
		assertThat(entity.getCreated()).isEqualTo(TIMESTAMP.plusDays(1));
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(ErrandProcessActivityEntity.create()).hasAllNullFieldsOrProperties();
		assertThat(new ErrandProcessActivityEntity()).hasAllNullFieldsOrProperties();
	}

	@Test
	void prePersistSetsCreated() {
		final var entity = ErrandProcessActivityEntity.create();

		entity.prePersist();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS));
	}
}
