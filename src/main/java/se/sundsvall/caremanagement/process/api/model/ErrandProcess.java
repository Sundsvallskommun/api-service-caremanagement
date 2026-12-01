package se.sundsvall.caremanagement.process.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import org.springframework.format.annotation.DateTimeFormat;

import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME;

@Schema(description = "A process attached to an errand, and its state")
public class ErrandProcess {

	@Schema(description = "Unique id of the process row", examples = "1f0e4c21-4ba9-4f39-8a3b-9a6a1a9d1b77")
	private String id;

	@Schema(description = "The service running the process", examples = "pw-drakel")
	private String processService;

	@Schema(description = "The process model this instance runs, as the process engine names it", examples = "rakel-ekonomiskt-bistand")
	private String processKey;

	@Schema(description = "Id of the process instance in the process engine", examples = "8f1c2b6e-1f4a-4d61-9a0e-2b7c1f0a5e33")
	private String processInstanceId;

	@Schema(description = "The state the process is in", examples = "RUNNING", allowableValues = {
		"RUNNING", "WAITING", "RETRYING", "COMPLETED", "FAILED"
	})
	private String processStatus;

	@Schema(description = "Identifier of the activity the process is at, as the process model names it", examples = "investigation_phase")
	private String currentActivityId;

	@Schema(description = "Display name of the activity the process is at", examples = "Utredning")
	private String currentActivityName;

	@Schema(description = "When the process started", examples = "2026-09-14T08:55:11.004+02:00")
	@DateTimeFormat(iso = DATE_TIME)
	private OffsetDateTime started;

	@Schema(description = "When the process reached COMPLETED or FAILED. Cleared again if the instance comes back to life", examples = "2026-09-20T14:03:11.882+02:00")
	@DateTimeFormat(iso = DATE_TIME)
	private OffsetDateTime ended;

	@Schema(description = "Why the process failed or is retrying")
	private ProcessError error;

	@Schema(description = """
		The signals a caseworker can send right now through POST .../processes/{processInstanceId}/signals. Empty when the \
		process waits for no person, and always empty for a process that has completed.""")
	private List<ProcessSignal> awaitingSignals;

	@Schema(description = "When the process was first reported on the errand", examples = "2026-09-14T08:55:11.121+02:00")
	@DateTimeFormat(iso = DATE_TIME)
	private OffsetDateTime created;

	@Schema(description = "When the state of the process was last updated", examples = "2026-09-14T09:02:45.004+02:00")
	@DateTimeFormat(iso = DATE_TIME)
	private OffsetDateTime modified;

	public static ErrandProcess create() {
		return new ErrandProcess();
	}

	public String getId() {
		return id;
	}

	public void setId(final String id) {
		this.id = id;
	}

	public ErrandProcess withId(final String id) {
		this.id = id;
		return this;
	}

	public String getProcessService() {
		return processService;
	}

	public void setProcessService(final String processService) {
		this.processService = processService;
	}

	public ErrandProcess withProcessService(final String processService) {
		this.processService = processService;
		return this;
	}

	public String getProcessKey() {
		return processKey;
	}

	public void setProcessKey(final String processKey) {
		this.processKey = processKey;
	}

	public ErrandProcess withProcessKey(final String processKey) {
		this.processKey = processKey;
		return this;
	}

	public String getProcessInstanceId() {
		return processInstanceId;
	}

	public void setProcessInstanceId(final String processInstanceId) {
		this.processInstanceId = processInstanceId;
	}

	public ErrandProcess withProcessInstanceId(final String processInstanceId) {
		this.processInstanceId = processInstanceId;
		return this;
	}

	public String getProcessStatus() {
		return processStatus;
	}

	public void setProcessStatus(final String processStatus) {
		this.processStatus = processStatus;
	}

	public ErrandProcess withProcessStatus(final String processStatus) {
		this.processStatus = processStatus;
		return this;
	}

	public String getCurrentActivityId() {
		return currentActivityId;
	}

	public void setCurrentActivityId(final String currentActivityId) {
		this.currentActivityId = currentActivityId;
	}

	public ErrandProcess withCurrentActivityId(final String currentActivityId) {
		this.currentActivityId = currentActivityId;
		return this;
	}

	public String getCurrentActivityName() {
		return currentActivityName;
	}

	public void setCurrentActivityName(final String currentActivityName) {
		this.currentActivityName = currentActivityName;
	}

	public ErrandProcess withCurrentActivityName(final String currentActivityName) {
		this.currentActivityName = currentActivityName;
		return this;
	}

	public OffsetDateTime getStarted() {
		return started;
	}

	public void setStarted(final OffsetDateTime started) {
		this.started = started;
	}

	public ErrandProcess withStarted(final OffsetDateTime started) {
		this.started = started;
		return this;
	}

	public OffsetDateTime getEnded() {
		return ended;
	}

	public void setEnded(final OffsetDateTime ended) {
		this.ended = ended;
	}

	public ErrandProcess withEnded(final OffsetDateTime ended) {
		this.ended = ended;
		return this;
	}

	public ProcessError getError() {
		return error;
	}

	public void setError(final ProcessError error) {
		this.error = error;
	}

	public ErrandProcess withError(final ProcessError error) {
		this.error = error;
		return this;
	}

	public List<ProcessSignal> getAwaitingSignals() {
		return awaitingSignals;
	}

	public void setAwaitingSignals(final List<ProcessSignal> awaitingSignals) {
		this.awaitingSignals = awaitingSignals;
	}

	public ErrandProcess withAwaitingSignals(final List<ProcessSignal> awaitingSignals) {
		this.awaitingSignals = awaitingSignals;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public ErrandProcess withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public OffsetDateTime getModified() {
		return modified;
	}

	public void setModified(final OffsetDateTime modified) {
		this.modified = modified;
	}

	public ErrandProcess withModified(final OffsetDateTime modified) {
		this.modified = modified;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof final ErrandProcess that)) {
			return false;
		}
		return Objects.equals(id, that.id) && Objects.equals(processService, that.processService) && Objects.equals(processKey, that.processKey)
			&& Objects.equals(processInstanceId, that.processInstanceId) && Objects.equals(processStatus, that.processStatus)
			&& Objects.equals(currentActivityId, that.currentActivityId) && Objects.equals(currentActivityName, that.currentActivityName)
			&& Objects.equals(started, that.started) && Objects.equals(ended, that.ended) && Objects.equals(error, that.error)
			&& Objects.equals(awaitingSignals, that.awaitingSignals) && Objects.equals(created, that.created) && Objects.equals(modified, that.modified);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, processService, processKey, processInstanceId, processStatus, currentActivityId, currentActivityName, started, ended, error, awaitingSignals, created,
			modified);
	}

	@Override
	public String toString() {
		return "ErrandProcess{" +
			"id='" + id + '\'' +
			", processService='" + processService + '\'' +
			", processKey='" + processKey + '\'' +
			", processInstanceId='" + processInstanceId + '\'' +
			", processStatus='" + processStatus + '\'' +
			", currentActivityId='" + currentActivityId + '\'' +
			", currentActivityName='" + currentActivityName + '\'' +
			", started=" + started +
			", ended=" + ended +
			", error=" + error +
			", awaitingSignals=" + awaitingSignals +
			", created=" + created +
			", modified=" + modified +
			'}';
	}
}
