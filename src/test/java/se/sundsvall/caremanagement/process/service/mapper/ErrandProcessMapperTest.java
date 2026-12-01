package se.sundsvall.caremanagement.process.service.mapper;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import se.sundsvall.caremanagement.process.api.model.ErrandProcessReport;
import se.sundsvall.caremanagement.process.api.model.ProcessActivity;
import se.sundsvall.caremanagement.process.api.model.ProcessError;
import se.sundsvall.caremanagement.process.api.model.ProcessSignal;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessActivityEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessSignalEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.caremanagement.process.integration.db.model.ActivitySeverity.ERROR;
import static se.sundsvall.caremanagement.process.integration.db.model.ActivitySeverity.INFO;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.COMPLETED;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.RETRYING;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.WAITING;

class ErrandProcessMapperTest {

	private static final OffsetDateTime TIMESTAMP = OffsetDateTime.parse("2026-12-01T10:00:00Z");
	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneId.of("UTC"));

	@Test
	void toErrandProcessMapsEveryField() {
		final var entity = entity(WAITING).withErrorCode("RETRY").withErrorMessage("message");
		final var signals = List.of(ErrandProcessSignalEntity.create().withName("approve").withLabel("Approve"));

		final var result = ErrandProcessMapper.toErrandProcess(entity, signals);

		assertThat(result.getId()).isEqualTo("row-1");
		assertThat(result.getProcessService()).isEqualTo("pw-drakel");
		assertThat(result.getProcessKey()).isEqualTo("key");
		assertThat(result.getProcessInstanceId()).isEqualTo("instance-1");
		assertThat(result.getProcessStatus()).isEqualTo("WAITING");
		assertThat(result.getCurrentActivityId()).isEqualTo("activity");
		assertThat(result.getCurrentActivityName()).isEqualTo("Activity");
		assertThat(result.getStarted()).isEqualTo(TIMESTAMP);
		assertThat(result.getEnded()).isNull();
		assertThat(result.getError()).isEqualTo(ProcessError.create().withCode("RETRY").withMessage("message"));
		assertThat(result.getAwaitingSignals()).containsExactly(ProcessSignal.create().withName("approve").withLabel("Approve"));
		assertThat(result.getCreated()).isEqualTo(TIMESTAMP.plusDays(1));
		assertThat(result.getModified()).isEqualTo(TIMESTAMP.plusDays(2));
	}

	@Test
	void toErrandProcessOfACompletedInstanceWaitsForNothingAndHasNoError() {
		final var result = ErrandProcessMapper.toErrandProcess(entity(COMPLETED), List.of(ErrandProcessSignalEntity.create().withName("approve")));

		assertThat(result.getAwaitingSignals()).isEmpty();
		assertThat(result.getError()).isNull();
		assertThat(result.getEnded()).isEqualTo(OffsetDateTime.now(CLOCK));
	}

	@Test
	void toErrandProcessKeepsAnErrorWithOnlyAMessage() {
		final var result = ErrandProcessMapper.toErrandProcess(entity(RETRYING).withErrorMessage("message"), List.of());

		assertThat(result.getError()).isEqualTo(ProcessError.create().withMessage("message"));
	}

	@Test
	void toErrandProcessesGivesEachInstanceItsOwnSignals() {
		final var first = entity(WAITING).withId("row-1");
		final var second = entity(WAITING).withId("row-2");

		final var result = ErrandProcessMapper.toErrandProcesses(List.of(first, second), Map.of("row-1", List.of(ErrandProcessSignalEntity.create().withName("approve"))));

		assertThat(result).hasSize(2);
		assertThat(result.getFirst().getAwaitingSignals()).extracting(ProcessSignal::getName).containsExactly("approve");
		assertThat(result.getLast().getAwaitingSignals()).isEmpty();
	}

	@Test
	void toErrandProcessEntityTakesTheReportAndLeavesTheStatus() {
		final var report = report().withError(ProcessError.create().withCode("INCIDENT").withMessage("message"));

		final var result = ErrandProcessMapper.toErrandProcessEntity("2281", "namespace", "errand-1", "instance-1", report);

		assertThat(result.getErrandId()).isEqualTo("errand-1");
		assertThat(result.getMunicipalityId()).isEqualTo("2281");
		assertThat(result.getNamespace()).isEqualTo("namespace");
		assertThat(result.getProcessService()).isEqualTo("pw-drakel");
		assertThat(result.getProcessKey()).isEqualTo("key");
		assertThat(result.getProcessInstanceId()).isEqualTo("instance-1");
		assertThat(result.getCurrentActivityId()).isEqualTo("activity");
		assertThat(result.getCurrentActivityName()).isEqualTo("Activity");
		assertThat(result.getErrorCode()).isEqualTo("INCIDENT");
		assertThat(result.getErrorMessage()).isEqualTo("message");
		assertThat(result.getStarted()).isEqualTo(TIMESTAMP);
		assertThat(result.getProcessStatus()).isNull();
	}

	@Test
	void updateErrandProcessEntityReplacesActivityAndErrorAndKeepsTheStart() {
		final var entity = entity(RETRYING).withErrorCode("RETRY").withErrorMessage("message");
		final var report = report().withStarted(null).withProcessStatus("COMPLETED").withCurrentActivityId("end").withCurrentActivityName("End");

		ErrandProcessMapper.updateErrandProcessEntity(entity, report, CLOCK);

		assertThat(entity.getCurrentActivityId()).isEqualTo("end");
		assertThat(entity.getCurrentActivityName()).isEqualTo("End");
		assertThat(entity.getErrorCode()).isNull();
		assertThat(entity.getErrorMessage()).isNull();
		assertThat(entity.getStarted()).isEqualTo(TIMESTAMP);
		assertThat(entity.getProcessStatus()).isEqualTo(COMPLETED);
	}

	@Test
	void updateErrandProcessEntityTakesANewStart() {
		final var entity = entity(WAITING);

		ErrandProcessMapper.updateErrandProcessEntity(entity, report().withStarted(TIMESTAMP.plusHours(1)), CLOCK);

		assertThat(entity.getStarted()).isEqualTo(TIMESTAMP.plusHours(1));
	}

	@Test
	void toErrandProcessActivityEntityMapsTheActivity() {
		final var activity = ProcessActivity.create()
			.withActivityType("PHASE")
			.withActivityId("review")
			.withActivityName("Review")
			.withSeverity("ERROR")
			.withMessage("message")
			.withErrorCode("code")
			.withOccurredAt(TIMESTAMP);

		final var result = ErrandProcessMapper.toErrandProcessActivityEntity("row-1", "errand-1", "task-1", activity);

		assertThat(result.getErrandProcessId()).isEqualTo("row-1");
		assertThat(result.getErrandId()).isEqualTo("errand-1");
		assertThat(result.getExternalTaskId()).isEqualTo("task-1");
		assertThat(result.getActivityType()).isEqualTo("PHASE");
		assertThat(result.getActivityId()).isEqualTo("review");
		assertThat(result.getActivityName()).isEqualTo("Review");
		assertThat(result.getSeverity()).isEqualTo(ERROR);
		assertThat(result.getMessage()).isEqualTo("message");
		assertThat(result.getErrorCode()).isEqualTo("code");
		assertThat(result.getOccurredAt()).isEqualTo(TIMESTAMP);
	}

	@Test
	void toErrandProcessActivityEntityDefaultsTheSeverityToInfo() {
		final var result = ErrandProcessMapper.toErrandProcessActivityEntity("row-1", "errand-1", null, ProcessActivity.create().withActivityType("PHASE"));

		assertThat(result.getSeverity()).isEqualTo(INFO);
	}

	@Test
	void toProcessActivityResolvesTheInstance() {
		final var entity = ErrandProcessActivityEntity.create()
			.withId("activity-1")
			.withErrandProcessId("row-1")
			.withActivityType("PHASE")
			.withActivityId("review")
			.withActivityName("Review")
			.withSeverity(INFO)
			.withMessage("message")
			.withErrorCode("code")
			.withOccurredAt(TIMESTAMP)
			.withCreated(TIMESTAMP.plusSeconds(1));

		final var result = ErrandProcessMapper.toProcessActivity(entity, Map.of("row-1", "instance-1"));

		assertThat(result).isEqualTo(ProcessActivity.create()
			.withId("activity-1")
			.withProcessInstanceId("instance-1")
			.withActivityType("PHASE")
			.withActivityId("review")
			.withActivityName("Review")
			.withSeverity("INFO")
			.withMessage("message")
			.withErrorCode("code")
			.withOccurredAt(TIMESTAMP)
			.withCreated(TIMESTAMP.plusSeconds(1)));
	}

	@Test
	void toProcessActivityWithoutInstance() {
		final var result = ErrandProcessMapper.toProcessActivity(ErrandProcessActivityEntity.create().withId("activity-1").withSeverity(INFO), Map.of());

		assertThat(result.getProcessInstanceId()).isNull();
	}

	private static ErrandProcessEntity entity(final ProcessStatus status) {
		final var entity = ErrandProcessEntity.create()
			.withId("row-1")
			.withProcessService("pw-drakel")
			.withProcessKey("key")
			.withProcessInstanceId("instance-1")
			.withCurrentActivityId("activity")
			.withCurrentActivityName("Activity")
			.withStarted(TIMESTAMP)
			.withCreated(TIMESTAMP.plusDays(1))
			.withModified(TIMESTAMP.plusDays(2));
		entity.applyStatus(status, CLOCK);
		return entity;
	}

	private static ErrandProcessReport report() {
		return ErrandProcessReport.create()
			.withProcessService("pw-drakel")
			.withProcessKey("key")
			.withProcessStatus("WAITING")
			.withCurrentActivityId("activity")
			.withCurrentActivityName("Activity")
			.withStarted(TIMESTAMP);
	}
}
