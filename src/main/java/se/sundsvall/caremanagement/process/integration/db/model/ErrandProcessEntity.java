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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.TimeZoneStorage;

import static java.lang.Boolean.TRUE;
import static java.time.OffsetDateTime.now;
import static java.time.temporal.ChronoUnit.MICROS;
import static java.util.Objects.nonNull;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/** The state of a process instance attached to an errand, as pw-drakel last reported it. */
@Entity
@Table(name = "errand_process",
	indexes = {
		@Index(name = "idx_errand_process_errand_id", columnList = "errand_id")
	},
	uniqueConstraints = {
		@UniqueConstraint(name = "uq_errand_process_process_instance_id", columnNames = "process_instance_id"),
		@UniqueConstraint(name = "uq_errand_process_one_active_per_errand", columnNames = {
			"errand_id", "active_marker"
		})
	})
public class ErrandProcessEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	@Column(name = "id", length = 36)
	private String id;

	@Column(name = "errand_id", nullable = false, length = 36)
	private String errandId;

	@Column(name = "municipality_id", nullable = false, length = 8)
	private String municipalityId;

	@Column(name = "namespace", nullable = false, length = 32)
	private String namespace;

	@Column(name = "process_service", nullable = false, length = 64)
	private String processService;

	@Column(name = "process_key", nullable = false, length = 128)
	private String processKey;

	@Column(name = "process_instance_id", nullable = false, length = 64)
	private String processInstanceId;

	@Enumerated(EnumType.STRING)
	@Column(name = "process_status", nullable = false, length = 32)
	private ProcessStatus processStatus;

	@Column(name = "current_activity_id", length = 255)
	private String currentActivityId;

	@Column(name = "current_activity_name", length = 255)
	private String currentActivityName;

	/** The external task that reported RUNNING and has not reported since. A second one meeting it is a parallel branch. */
	@Column(name = "outstanding_external_task_id", length = 64)
	private String outstandingExternalTaskId;

	@Column(name = "error_code", length = 64)
	private String errorCode;

	@Column(name = "error_message", length = 2048)
	private String errorMessage;

	@Column(name = "started")
	@TimeZoneStorage(NORMALIZE)
	private OffsetDateTime started;

	@Column(name = "ended")
	@TimeZoneStorage(NORMALIZE)
	private OffsetDateTime ended;

	/** TRUE while live and null once terminal, never FALSE, so the unique key allows one live instance per errand. */
	@Column(name = "active_marker")
	private Boolean activeMarker;

	@Column(name = "created", nullable = false)
	@TimeZoneStorage(NORMALIZE)
	private OffsetDateTime created;

	@Column(name = "modified")
	@TimeZoneStorage(NORMALIZE)
	private OffsetDateTime modified;

	public static ErrandProcessEntity create() {
		return new ErrandProcessEntity();
	}

	@PrePersist
	void prePersist() {
		created = now().truncatedTo(MICROS);
	}

	@PreUpdate
	void preUpdate() {
		modified = now().truncatedTo(MICROS);
	}

	/**
	 * The only way to set the status: a terminal status clears the active marker and sets the end time (kept when the
	 * same terminal status is reported again), a live one gives the marker back and clears the end time.
	 */
	public void applyStatus(final ProcessStatus status, final Clock clock) {
		final var repeated = status == processStatus && nonNull(ended);
		processStatus = status;

		if (!status.isTerminal()) {
			activeMarker = TRUE;
			ended = null;
			return;
		}

		activeMarker = null;
		if (!repeated) {
			ended = now(clock).truncatedTo(MICROS);
		}
	}

	public boolean isLive() {
		return nonNull(activeMarker);
	}

	public String getId() {
		return id;
	}

	public void setId(final String id) {
		this.id = id;
	}

	public ErrandProcessEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public String getErrandId() {
		return errandId;
	}

	public void setErrandId(final String errandId) {
		this.errandId = errandId;
	}

	public ErrandProcessEntity withErrandId(final String errandId) {
		this.errandId = errandId;
		return this;
	}

	public String getMunicipalityId() {
		return municipalityId;
	}

	public void setMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
	}

	public ErrandProcessEntity withMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
		return this;
	}

	public String getNamespace() {
		return namespace;
	}

	public void setNamespace(final String namespace) {
		this.namespace = namespace;
	}

	public ErrandProcessEntity withNamespace(final String namespace) {
		this.namespace = namespace;
		return this;
	}

	public String getProcessService() {
		return processService;
	}

	public void setProcessService(final String processService) {
		this.processService = processService;
	}

	public ErrandProcessEntity withProcessService(final String processService) {
		this.processService = processService;
		return this;
	}

	public String getProcessKey() {
		return processKey;
	}

	public void setProcessKey(final String processKey) {
		this.processKey = processKey;
	}

	public ErrandProcessEntity withProcessKey(final String processKey) {
		this.processKey = processKey;
		return this;
	}

	public String getProcessInstanceId() {
		return processInstanceId;
	}

	public void setProcessInstanceId(final String processInstanceId) {
		this.processInstanceId = processInstanceId;
	}

	public ErrandProcessEntity withProcessInstanceId(final String processInstanceId) {
		this.processInstanceId = processInstanceId;
		return this;
	}

	public ProcessStatus getProcessStatus() {
		return processStatus;
	}

	public String getCurrentActivityId() {
		return currentActivityId;
	}

	public void setCurrentActivityId(final String currentActivityId) {
		this.currentActivityId = currentActivityId;
	}

	public ErrandProcessEntity withCurrentActivityId(final String currentActivityId) {
		this.currentActivityId = currentActivityId;
		return this;
	}

	public String getCurrentActivityName() {
		return currentActivityName;
	}

	public void setCurrentActivityName(final String currentActivityName) {
		this.currentActivityName = currentActivityName;
	}

	public ErrandProcessEntity withCurrentActivityName(final String currentActivityName) {
		this.currentActivityName = currentActivityName;
		return this;
	}

	public String getOutstandingExternalTaskId() {
		return outstandingExternalTaskId;
	}

	public void setOutstandingExternalTaskId(final String outstandingExternalTaskId) {
		this.outstandingExternalTaskId = outstandingExternalTaskId;
	}

	public ErrandProcessEntity withOutstandingExternalTaskId(final String outstandingExternalTaskId) {
		this.outstandingExternalTaskId = outstandingExternalTaskId;
		return this;
	}

	public String getErrorCode() {
		return errorCode;
	}

	public void setErrorCode(final String errorCode) {
		this.errorCode = errorCode;
	}

	public ErrandProcessEntity withErrorCode(final String errorCode) {
		this.errorCode = errorCode;
		return this;
	}

	public String getErrorMessage() {
		return errorMessage;
	}

	public void setErrorMessage(final String errorMessage) {
		this.errorMessage = errorMessage;
	}

	public ErrandProcessEntity withErrorMessage(final String errorMessage) {
		this.errorMessage = errorMessage;
		return this;
	}

	public OffsetDateTime getStarted() {
		return started;
	}

	public void setStarted(final OffsetDateTime started) {
		this.started = started;
	}

	public ErrandProcessEntity withStarted(final OffsetDateTime started) {
		this.started = started;
		return this;
	}

	public OffsetDateTime getEnded() {
		return ended;
	}

	public Boolean getActiveMarker() {
		return activeMarker;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public ErrandProcessEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public OffsetDateTime getModified() {
		return modified;
	}

	public void setModified(final OffsetDateTime modified) {
		this.modified = modified;
	}

	public ErrandProcessEntity withModified(final OffsetDateTime modified) {
		this.modified = modified;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof final ErrandProcessEntity that)) {
			return false;
		}
		return Objects.equals(id, that.id) && Objects.equals(errandId, that.errandId) && Objects.equals(municipalityId, that.municipalityId)
			&& Objects.equals(namespace, that.namespace) && Objects.equals(processService, that.processService) && Objects.equals(processKey, that.processKey)
			&& Objects.equals(processInstanceId, that.processInstanceId) && processStatus == that.processStatus && Objects.equals(currentActivityId, that.currentActivityId)
			&& Objects.equals(currentActivityName, that.currentActivityName) && Objects.equals(outstandingExternalTaskId, that.outstandingExternalTaskId)
			&& Objects.equals(errorCode, that.errorCode) && Objects.equals(errorMessage, that.errorMessage) && Objects.equals(started, that.started)
			&& Objects.equals(ended, that.ended) && Objects.equals(activeMarker, that.activeMarker) && Objects.equals(created, that.created)
			&& Objects.equals(modified, that.modified);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, errandId, municipalityId, namespace, processService, processKey, processInstanceId, processStatus, currentActivityId, currentActivityName,
			outstandingExternalTaskId, errorCode, errorMessage, started, ended, activeMarker, created, modified);
	}

	@Override
	public String toString() {
		return "ErrandProcessEntity{" +
			"id='" + id + '\'' +
			", errandId='" + errandId + '\'' +
			", municipalityId='" + municipalityId + '\'' +
			", namespace='" + namespace + '\'' +
			", processService='" + processService + '\'' +
			", processKey='" + processKey + '\'' +
			", processInstanceId='" + processInstanceId + '\'' +
			", processStatus=" + processStatus +
			", currentActivityId='" + currentActivityId + '\'' +
			", currentActivityName='" + currentActivityName + '\'' +
			", outstandingExternalTaskId='" + outstandingExternalTaskId + '\'' +
			", errorCode='" + errorCode + '\'' +
			", errorMessage='" + errorMessage + '\'' +
			", started=" + started +
			", ended=" + ended +
			", activeMarker=" + activeMarker +
			", created=" + created +
			", modified=" + modified +
			'}';
	}
}
