package se.sundsvall.caremanagement.process.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.springframework.format.annotation.DateTimeFormat;
import se.sundsvall.dept44.common.validators.annotation.OneOf;

import static io.swagger.v3.oas.annotations.media.Schema.AccessMode.READ_ONLY;
import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME;

@Schema(description = "An entry in the process activity log of an errand")
public class ProcessActivity {

	@Schema(description = "Unique id of the entry", examples = "e1ec7cf3-1c85-4f0a-9dbc-6e3f3d3d0a41", accessMode = READ_ONLY)
	private String id;

	@Schema(description = "The process instance the entry belongs to", examples = "8f1c2b6e-1f4a-4d61-9a0e-2b7c1f0a5e33", accessMode = READ_ONLY)
	private String processInstanceId;

	@Schema(description = "Kind of entry. A free string that this service stores without interpreting it", examples = "PHASE")
	@NotBlank
	@Size(max = 64)
	private String activityType;

	@Schema(description = "Identifier of the activity in the process model", examples = "review_phase")
	@Size(max = 255)
	private String activityId;

	@Schema(description = "Display name of the activity", examples = "Granskning")
	@Size(max = 255)
	private String activityName;

	@Schema(description = "Severity of the entry. Defaults to INFO", examples = "INFO", allowableValues = {
		"INFO", "WARN", "ERROR"
	})
	@OneOf(value = {
		"INFO", "WARN", "ERROR"
	}, nullable = true)
	private String severity;

	@Schema(description = "Free text describing what happened. Must not carry personal data", examples = "Granskning påbörjad")
	@Size(max = 2048)
	private String message;

	@Schema(description = "Error code, set for entries reporting a failure", examples = "INCIDENT")
	@Size(max = 64)
	private String errorCode;

	@Schema(description = "When the entry happened, read from the clock of the process", examples = "2026-09-14T09:02:44.910+02:00")
	@NotNull
	@DateTimeFormat(iso = DATE_TIME)
	private OffsetDateTime occurredAt;

	@Schema(description = "When the entry was stored, read from the clock of this service", examples = "2026-09-14T09:02:45.121+02:00", accessMode = READ_ONLY)
	@DateTimeFormat(iso = DATE_TIME)
	private OffsetDateTime created;

	public static ProcessActivity create() {
		return new ProcessActivity();
	}

	public String getId() {
		return id;
	}

	public void setId(final String id) {
		this.id = id;
	}

	public ProcessActivity withId(final String id) {
		this.id = id;
		return this;
	}

	public String getProcessInstanceId() {
		return processInstanceId;
	}

	public void setProcessInstanceId(final String processInstanceId) {
		this.processInstanceId = processInstanceId;
	}

	public ProcessActivity withProcessInstanceId(final String processInstanceId) {
		this.processInstanceId = processInstanceId;
		return this;
	}

	public String getActivityType() {
		return activityType;
	}

	public void setActivityType(final String activityType) {
		this.activityType = activityType;
	}

	public ProcessActivity withActivityType(final String activityType) {
		this.activityType = activityType;
		return this;
	}

	public String getActivityId() {
		return activityId;
	}

	public void setActivityId(final String activityId) {
		this.activityId = activityId;
	}

	public ProcessActivity withActivityId(final String activityId) {
		this.activityId = activityId;
		return this;
	}

	public String getActivityName() {
		return activityName;
	}

	public void setActivityName(final String activityName) {
		this.activityName = activityName;
	}

	public ProcessActivity withActivityName(final String activityName) {
		this.activityName = activityName;
		return this;
	}

	public String getSeverity() {
		return severity;
	}

	public void setSeverity(final String severity) {
		this.severity = severity;
	}

	public ProcessActivity withSeverity(final String severity) {
		this.severity = severity;
		return this;
	}

	public String getMessage() {
		return message;
	}

	public void setMessage(final String message) {
		this.message = message;
	}

	public ProcessActivity withMessage(final String message) {
		this.message = message;
		return this;
	}

	public String getErrorCode() {
		return errorCode;
	}

	public void setErrorCode(final String errorCode) {
		this.errorCode = errorCode;
	}

	public ProcessActivity withErrorCode(final String errorCode) {
		this.errorCode = errorCode;
		return this;
	}

	public OffsetDateTime getOccurredAt() {
		return occurredAt;
	}

	public void setOccurredAt(final OffsetDateTime occurredAt) {
		this.occurredAt = occurredAt;
	}

	public ProcessActivity withOccurredAt(final OffsetDateTime occurredAt) {
		this.occurredAt = occurredAt;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public ProcessActivity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof final ProcessActivity that)) {
			return false;
		}
		return Objects.equals(id, that.id) && Objects.equals(processInstanceId, that.processInstanceId) && Objects.equals(activityType, that.activityType)
			&& Objects.equals(activityId, that.activityId) && Objects.equals(activityName, that.activityName) && Objects.equals(severity, that.severity)
			&& Objects.equals(message, that.message) && Objects.equals(errorCode, that.errorCode) && Objects.equals(occurredAt, that.occurredAt)
			&& Objects.equals(created, that.created);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, processInstanceId, activityType, activityId, activityName, severity, message, errorCode, occurredAt, created);
	}

	@Override
	public String toString() {
		return "ProcessActivity{" +
			"id='" + id + '\'' +
			", processInstanceId='" + processInstanceId + '\'' +
			", activityType='" + activityType + '\'' +
			", activityId='" + activityId + '\'' +
			", activityName='" + activityName + '\'' +
			", severity='" + severity + '\'' +
			", message='" + message + '\'' +
			", errorCode='" + errorCode + '\'' +
			", occurredAt=" + occurredAt +
			", created=" + created +
			'}';
	}
}
