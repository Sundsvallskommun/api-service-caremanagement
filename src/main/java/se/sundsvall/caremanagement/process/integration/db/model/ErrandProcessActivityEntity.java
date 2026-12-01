package se.sundsvall.caremanagement.process.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.TimeZoneStorage;

import static java.time.OffsetDateTime.now;
import static java.time.temporal.ChronoUnit.MICROS;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/** Append-only log of what a process did. The type and id of an activity are stored as reported, not interpreted. */
@Entity
@Table(name = "errand_process_activity",
	indexes = {
		@Index(name = "idx_errand_process_activity_process_occurred", columnList = "errand_process_id,occurred_at"),
		@Index(name = "idx_errand_process_activity_errand_occurred", columnList = "errand_id,occurred_at"),
		@Index(name = "idx_errand_process_activity_created", columnList = "created")
	},
	uniqueConstraints = {
		@UniqueConstraint(name = "uq_errand_process_activity_idempotency", columnNames = {
			"errand_process_id", "external_task_id", "activity_id"
		})
	})
public class ErrandProcessActivityEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	@Column(name = "id", length = 36)
	private String id;

	@Column(name = "errand_process_id", nullable = false, length = 36)
	private String errandProcessId;

	@Column(name = "errand_id", nullable = false, length = 36)
	private String errandId;

	@Column(name = "external_task_id", length = 64)
	private String externalTaskId;

	@Column(name = "activity_type", nullable = false, length = 64)
	private String activityType;

	@Column(name = "activity_id", length = 255)
	private String activityId;

	@Column(name = "activity_name", length = 255)
	private String activityName;

	@Enumerated(EnumType.STRING)
	@Column(name = "severity", nullable = false, length = 16)
	private ActivitySeverity severity;

	@Column(name = "message", length = 2048)
	private String message;

	@Column(name = "error_code", length = 64)
	private String errorCode;

	/** The clock of the process, as opposed to {@link #created}, which is careM's. */
	@Column(name = "occurred_at", nullable = false)
	@TimeZoneStorage(NORMALIZE)
	private OffsetDateTime occurredAt;

	@Column(name = "created", nullable = false)
	@TimeZoneStorage(NORMALIZE)
	private OffsetDateTime created;

	public static ErrandProcessActivityEntity create() {
		return new ErrandProcessActivityEntity();
	}

	@PrePersist
	void prePersist() {
		created = now().truncatedTo(MICROS);
	}

	public String getId() {
		return id;
	}

	public void setId(final String id) {
		this.id = id;
	}

	public ErrandProcessActivityEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public String getErrandProcessId() {
		return errandProcessId;
	}

	public void setErrandProcessId(final String errandProcessId) {
		this.errandProcessId = errandProcessId;
	}

	public ErrandProcessActivityEntity withErrandProcessId(final String errandProcessId) {
		this.errandProcessId = errandProcessId;
		return this;
	}

	public String getErrandId() {
		return errandId;
	}

	public void setErrandId(final String errandId) {
		this.errandId = errandId;
	}

	public ErrandProcessActivityEntity withErrandId(final String errandId) {
		this.errandId = errandId;
		return this;
	}

	public String getExternalTaskId() {
		return externalTaskId;
	}

	public void setExternalTaskId(final String externalTaskId) {
		this.externalTaskId = externalTaskId;
	}

	public ErrandProcessActivityEntity withExternalTaskId(final String externalTaskId) {
		this.externalTaskId = externalTaskId;
		return this;
	}

	public String getActivityType() {
		return activityType;
	}

	public void setActivityType(final String activityType) {
		this.activityType = activityType;
	}

	public ErrandProcessActivityEntity withActivityType(final String activityType) {
		this.activityType = activityType;
		return this;
	}

	public String getActivityId() {
		return activityId;
	}

	public void setActivityId(final String activityId) {
		this.activityId = activityId;
	}

	public ErrandProcessActivityEntity withActivityId(final String activityId) {
		this.activityId = activityId;
		return this;
	}

	public String getActivityName() {
		return activityName;
	}

	public void setActivityName(final String activityName) {
		this.activityName = activityName;
	}

	public ErrandProcessActivityEntity withActivityName(final String activityName) {
		this.activityName = activityName;
		return this;
	}

	public ActivitySeverity getSeverity() {
		return severity;
	}

	public void setSeverity(final ActivitySeverity severity) {
		this.severity = severity;
	}

	public ErrandProcessActivityEntity withSeverity(final ActivitySeverity severity) {
		this.severity = severity;
		return this;
	}

	public String getMessage() {
		return message;
	}

	public void setMessage(final String message) {
		this.message = message;
	}

	public ErrandProcessActivityEntity withMessage(final String message) {
		this.message = message;
		return this;
	}

	public String getErrorCode() {
		return errorCode;
	}

	public void setErrorCode(final String errorCode) {
		this.errorCode = errorCode;
	}

	public ErrandProcessActivityEntity withErrorCode(final String errorCode) {
		this.errorCode = errorCode;
		return this;
	}

	public OffsetDateTime getOccurredAt() {
		return occurredAt;
	}

	public void setOccurredAt(final OffsetDateTime occurredAt) {
		this.occurredAt = occurredAt;
	}

	public ErrandProcessActivityEntity withOccurredAt(final OffsetDateTime occurredAt) {
		this.occurredAt = occurredAt;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public ErrandProcessActivityEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof final ErrandProcessActivityEntity that)) {
			return false;
		}
		return Objects.equals(id, that.id) && Objects.equals(errandProcessId, that.errandProcessId) && Objects.equals(errandId, that.errandId)
			&& Objects.equals(externalTaskId, that.externalTaskId) && Objects.equals(activityType, that.activityType) && Objects.equals(activityId, that.activityId)
			&& Objects.equals(activityName, that.activityName) && severity == that.severity && Objects.equals(message, that.message)
			&& Objects.equals(errorCode, that.errorCode) && Objects.equals(occurredAt, that.occurredAt) && Objects.equals(created, that.created);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, errandProcessId, errandId, externalTaskId, activityType, activityId, activityName, severity, message, errorCode, occurredAt, created);
	}

	@Override
	public String toString() {
		return "ErrandProcessActivityEntity{" +
			"id='" + id + '\'' +
			", errandProcessId='" + errandProcessId + '\'' +
			", errandId='" + errandId + '\'' +
			", externalTaskId='" + externalTaskId + '\'' +
			", activityType='" + activityType + '\'' +
			", activityId='" + activityId + '\'' +
			", activityName='" + activityName + '\'' +
			", severity=" + severity +
			", message='" + message + '\'' +
			", errorCode='" + errorCode + '\'' +
			", occurredAt=" + occurredAt +
			", created=" + created +
			'}';
	}
}
