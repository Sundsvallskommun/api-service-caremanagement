package se.sundsvall.caremanagement.process.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import org.springframework.format.annotation.DateTimeFormat;
import se.sundsvall.dept44.common.validators.annotation.OneOf;

import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME;

@Schema(description = "What a process reports about itself: the state it is in, what it did and what it waits for")
public class ErrandProcessReport {

	@Schema(description = "The service running the process. Only pw-drakel is accepted", examples = "pw-drakel")
	@NotBlank
	@Size(max = 64)
	private String processService;

	@Schema(description = "The process model this instance runs, as the process engine names it", examples = "rakel-ekonomiskt-bistand")
	@NotBlank
	@Size(max = 128)
	private String processKey;

	@Schema(description = "Id of the process instance. Normally left out: the path carries it, and a different one here is refused",
		examples = "8f1c2b6e-1f4a-4d61-9a0e-2b7c1f0a5e33")
	@Size(max = 64)
	@Pattern(regexp = "\\S+", message = "must be an id, without blanks")
	private String processInstanceId;

	@Schema(description = "The state the process is in", examples = "RUNNING", allowableValues = {
		"RUNNING", "WAITING", "RETRYING", "COMPLETED", "FAILED"
	})
	@OneOf({
		"RUNNING", "WAITING", "RETRYING", "COMPLETED", "FAILED"
	})
	private String processStatus;

	@Schema(description = "Identifier of the activity the process is at, as the process model names it", examples = "investigation_phase")
	@Size(max = 255)
	private String currentActivityId;

	@Schema(description = "Display name of the activity the process is at", examples = "Utredning")
	@Size(max = 255)
	private String currentActivityName;

	@Schema(description = "The external task the report was made from. With the activity ids it keeps a replayed report from adding duplicate activities",
		examples = "a91c7f30-4d2b-11f0-9e21-0242ac120004")
	@Size(max = 64)
	private String externalTaskId;

	@Schema(description = "The version of the errand the work step read. Accepted but not checked", examples = "7")
	private Long errandVersion;

	@Schema(description = "When the process started. A later report that leaves it out does not clear it", examples = "2026-09-14T08:55:11.004+02:00")
	@DateTimeFormat(iso = DATE_TIME)
	private OffsetDateTime started;

	@Schema(description = "Why the process failed or is retrying")
	@Valid
	private ProcessError error;

	@Schema(description = "What the process did, appended to the process activity log of the errand")
	@Valid
	@Size(max = 100)
	private List<@NotNull ProcessActivity> activities;

	@Schema(description = "The signals a caseworker can send right now. Replaces what the previous report said; left out or empty means none")
	@Valid
	@Size(max = 50)
	private List<@NotNull ProcessSignal> awaitingSignals;

	public static ErrandProcessReport create() {
		return new ErrandProcessReport();
	}

	public String getProcessService() {
		return processService;
	}

	public void setProcessService(final String processService) {
		this.processService = processService;
	}

	public ErrandProcessReport withProcessService(final String processService) {
		this.processService = processService;
		return this;
	}

	public String getProcessKey() {
		return processKey;
	}

	public void setProcessKey(final String processKey) {
		this.processKey = processKey;
	}

	public ErrandProcessReport withProcessKey(final String processKey) {
		this.processKey = processKey;
		return this;
	}

	public String getProcessInstanceId() {
		return processInstanceId;
	}

	public void setProcessInstanceId(final String processInstanceId) {
		this.processInstanceId = processInstanceId;
	}

	public ErrandProcessReport withProcessInstanceId(final String processInstanceId) {
		this.processInstanceId = processInstanceId;
		return this;
	}

	public String getProcessStatus() {
		return processStatus;
	}

	public void setProcessStatus(final String processStatus) {
		this.processStatus = processStatus;
	}

	public ErrandProcessReport withProcessStatus(final String processStatus) {
		this.processStatus = processStatus;
		return this;
	}

	public String getCurrentActivityId() {
		return currentActivityId;
	}

	public void setCurrentActivityId(final String currentActivityId) {
		this.currentActivityId = currentActivityId;
	}

	public ErrandProcessReport withCurrentActivityId(final String currentActivityId) {
		this.currentActivityId = currentActivityId;
		return this;
	}

	public String getCurrentActivityName() {
		return currentActivityName;
	}

	public void setCurrentActivityName(final String currentActivityName) {
		this.currentActivityName = currentActivityName;
	}

	public ErrandProcessReport withCurrentActivityName(final String currentActivityName) {
		this.currentActivityName = currentActivityName;
		return this;
	}

	public String getExternalTaskId() {
		return externalTaskId;
	}

	public void setExternalTaskId(final String externalTaskId) {
		this.externalTaskId = externalTaskId;
	}

	public ErrandProcessReport withExternalTaskId(final String externalTaskId) {
		this.externalTaskId = externalTaskId;
		return this;
	}

	public Long getErrandVersion() {
		return errandVersion;
	}

	public void setErrandVersion(final Long errandVersion) {
		this.errandVersion = errandVersion;
	}

	public ErrandProcessReport withErrandVersion(final Long errandVersion) {
		this.errandVersion = errandVersion;
		return this;
	}

	public OffsetDateTime getStarted() {
		return started;
	}

	public void setStarted(final OffsetDateTime started) {
		this.started = started;
	}

	public ErrandProcessReport withStarted(final OffsetDateTime started) {
		this.started = started;
		return this;
	}

	public ProcessError getError() {
		return error;
	}

	public void setError(final ProcessError error) {
		this.error = error;
	}

	public ErrandProcessReport withError(final ProcessError error) {
		this.error = error;
		return this;
	}

	public List<ProcessActivity> getActivities() {
		return activities;
	}

	public void setActivities(final List<ProcessActivity> activities) {
		this.activities = activities;
	}

	public ErrandProcessReport withActivities(final List<ProcessActivity> activities) {
		this.activities = activities;
		return this;
	}

	public List<ProcessSignal> getAwaitingSignals() {
		return awaitingSignals;
	}

	public void setAwaitingSignals(final List<ProcessSignal> awaitingSignals) {
		this.awaitingSignals = awaitingSignals;
	}

	public ErrandProcessReport withAwaitingSignals(final List<ProcessSignal> awaitingSignals) {
		this.awaitingSignals = awaitingSignals;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof final ErrandProcessReport that)) {
			return false;
		}
		return Objects.equals(processService, that.processService) && Objects.equals(processKey, that.processKey)
			&& Objects.equals(processInstanceId, that.processInstanceId) && Objects.equals(processStatus, that.processStatus)
			&& Objects.equals(currentActivityId, that.currentActivityId) && Objects.equals(currentActivityName, that.currentActivityName)
			&& Objects.equals(externalTaskId, that.externalTaskId) && Objects.equals(errandVersion, that.errandVersion) && Objects.equals(started, that.started)
			&& Objects.equals(error, that.error) && Objects.equals(activities, that.activities) && Objects.equals(awaitingSignals, that.awaitingSignals);
	}

	@Override
	public int hashCode() {
		return Objects.hash(processService, processKey, processInstanceId, processStatus, currentActivityId, currentActivityName, externalTaskId, errandVersion, started, error,
			activities, awaitingSignals);
	}

	@Override
	public String toString() {
		return "ErrandProcessReport{" +
			"processService='" + processService + '\'' +
			", processKey='" + processKey + '\'' +
			", processInstanceId='" + processInstanceId + '\'' +
			", processStatus='" + processStatus + '\'' +
			", currentActivityId='" + currentActivityId + '\'' +
			", currentActivityName='" + currentActivityName + '\'' +
			", externalTaskId='" + externalTaskId + '\'' +
			", errandVersion=" + errandVersion +
			", started=" + started +
			", error=" + error +
			", activities=" + activities +
			", awaitingSignals=" + awaitingSignals +
			'}';
	}
}
