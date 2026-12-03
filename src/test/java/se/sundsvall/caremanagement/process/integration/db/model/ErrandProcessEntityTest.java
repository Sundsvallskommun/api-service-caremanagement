package se.sundsvall.caremanagement.process.integration.db.model;

import com.google.code.beanmatchers.BeanMatchers;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Random;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEqualsExcluding;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCodeExcluding;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToStringExcluding;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSettersExcluding;
import static java.time.OffsetDateTime.now;
import static java.time.temporal.ChronoUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.CoreMatchers.allOf;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.COMPLETED;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.FAILED;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.RUNNING;

class ErrandProcessEntityTest {

	private static final OffsetDateTime TIMESTAMP = OffsetDateTime.parse("2026-12-01T10:00:00Z");
	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneId.of("UTC"));
	private static final Clock LATER_CLOCK = Clock.fixed(Instant.parse("2026-12-02T12:00:00Z"), ZoneId.of("UTC"));
	private static final String[] OWNED_BY_APPLY_STATUS = {
		"processStatus", "ended", "activeMarker", "live"
	};

	@BeforeAll
	static void setup() {
		BeanMatchers.registerValueGenerator(() -> now().plusDays(new Random().nextInt()), OffsetDateTime.class);
	}

	@Test
	void testBean() {
		MatcherAssert.assertThat(ErrandProcessEntity.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSettersExcluding(OWNED_BY_APPLY_STATUS),
			hasValidBeanHashCodeExcluding(OWNED_BY_APPLY_STATUS),
			hasValidBeanEqualsExcluding(OWNED_BY_APPLY_STATUS),
			hasValidBeanToStringExcluding(OWNED_BY_APPLY_STATUS)));
	}

	@Test
	void testBuilderMethods() {
		final var entity = ErrandProcessEntity.create()
			.withId("id")
			.withErrandId("errandId")
			.withMunicipalityId("2281")
			.withNamespace("namespace")
			.withProcessService("pw-drakel")
			.withProcessKey("processKey")
			.withProcessInstanceId("processInstanceId")
			.withCurrentActivityId("currentActivityId")
			.withCurrentActivityName("currentActivityName")
			.withOutstandingExternalTaskId("outstandingExternalTaskId")
			.withErrorCode("errorCode")
			.withErrorMessage("errorMessage")
			.withStarted(TIMESTAMP)
			.withCreated(TIMESTAMP.plusDays(1))
			.withModified(TIMESTAMP.plusDays(2));

		assertThat(entity).hasNoNullFieldsOrPropertiesExcept(OWNED_BY_APPLY_STATUS);
		assertThat(entity.getId()).isEqualTo("id");
		assertThat(entity.getErrandId()).isEqualTo("errandId");
		assertThat(entity.getMunicipalityId()).isEqualTo("2281");
		assertThat(entity.getNamespace()).isEqualTo("namespace");
		assertThat(entity.getProcessService()).isEqualTo("pw-drakel");
		assertThat(entity.getProcessKey()).isEqualTo("processKey");
		assertThat(entity.getProcessInstanceId()).isEqualTo("processInstanceId");
		assertThat(entity.getCurrentActivityId()).isEqualTo("currentActivityId");
		assertThat(entity.getCurrentActivityName()).isEqualTo("currentActivityName");
		assertThat(entity.getOutstandingExternalTaskId()).isEqualTo("outstandingExternalTaskId");
		assertThat(entity.getErrorCode()).isEqualTo("errorCode");
		assertThat(entity.getErrorMessage()).isEqualTo("errorMessage");
		assertThat(entity.getStarted()).isEqualTo(TIMESTAMP);
		assertThat(entity.getCreated()).isEqualTo(TIMESTAMP.plusDays(1));
		assertThat(entity.getModified()).isEqualTo(TIMESTAMP.plusDays(2));
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(ErrandProcessEntity.create()).hasAllNullFieldsOrPropertiesExcept("live");
		assertThat(new ErrandProcessEntity()).hasAllNullFieldsOrPropertiesExcept("live");
	}

	@Test
	void equalsAndHashCodeCoverTheStatus() {
		final var running = ErrandProcessEntity.create().withId("id");
		running.applyStatus(RUNNING, CLOCK);
		final var failed = ErrandProcessEntity.create().withId("id");
		failed.applyStatus(FAILED, CLOCK);

		assertThat(running).isNotEqualTo(failed).doesNotHaveSameHashCodeAs(failed);
		assertThat(running.toString()).contains("processStatus=RUNNING", "activeMarker=true");
	}

	@Test
	void prePersistAndPreUpdateStampTheirTimes() {
		final var entity = ErrandProcessEntity.create();

		entity.prePersist();
		entity.preUpdate();

		assertThat(entity.getCreated()).isCloseTo(now(), within(2, SECONDS));
		assertThat(entity.getModified()).isCloseTo(now(), within(2, SECONDS));
	}

	@Test
	void applyLiveStatusSetsTheMarkerAndClearsTheEnd() {
		final var entity = ErrandProcessEntity.create();
		entity.applyStatus(FAILED, CLOCK);

		entity.applyStatus(RUNNING, CLOCK);

		assertThat(entity.getProcessStatus()).isEqualTo(RUNNING);
		assertThat(entity.getActiveMarker()).isTrue();
		assertThat(entity.isLive()).isTrue();
		assertThat(entity.getEnded()).isNull();
	}

	@Test
	void applyTerminalStatusClearsTheMarkerAndSetsTheEnd() {
		final var entity = ErrandProcessEntity.create();
		entity.applyStatus(RUNNING, CLOCK);

		entity.applyStatus(COMPLETED, CLOCK);

		assertThat(entity.getProcessStatus()).isEqualTo(COMPLETED);
		assertThat(entity.getActiveMarker()).isNull();
		assertThat(entity.isLive()).isFalse();
		assertThat(entity.getEnded()).isEqualTo(OffsetDateTime.now(CLOCK));
	}

	@Test
	void applySameTerminalStatusAgainKeepsTheEnd() {
		final var entity = ErrandProcessEntity.create();
		entity.applyStatus(FAILED, CLOCK);

		entity.applyStatus(FAILED, LATER_CLOCK);

		assertThat(entity.getEnded()).isEqualTo(OffsetDateTime.now(CLOCK));
	}

	@Test
	void applyAnotherTerminalStatusMovesTheEnd() {
		final var entity = ErrandProcessEntity.create();
		entity.applyStatus(FAILED, CLOCK);

		entity.applyStatus(COMPLETED, LATER_CLOCK);

		assertThat(entity.getEnded()).isEqualTo(OffsetDateTime.now(LATER_CLOCK));
	}
}
