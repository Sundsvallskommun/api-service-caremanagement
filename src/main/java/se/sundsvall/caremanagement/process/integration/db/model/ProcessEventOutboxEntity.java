package se.sundsvall.caremanagement.process.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.TimeZoneStorage;

import static java.time.OffsetDateTime.now;
import static java.time.temporal.ChronoUnit.MICROS;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

@Entity
@Table(name = "process_event_outbox",
	indexes = {
		@Index(name = "idx_process_event_outbox_dispatch", columnList = "delivered_at,created"),
		@Index(name = "idx_process_event_outbox_errand", columnList = "errand_id,delivered_at,created")
	})
public class ProcessEventOutboxEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	@Column(name = "id", length = 36)
	private String id;

	@Column(name = "municipality_id", nullable = false, length = 8)
	private String municipalityId;

	@Column(name = "namespace", nullable = false, length = 32)
	private String namespace;

	@Column(name = "errand_id", nullable = false, length = 36)
	private String errandId;

	@Column(name = "event_type", nullable = false, length = 16)
	private String eventType;

	@Column(name = "event_sub_type", nullable = false, length = 32)
	private String eventSubType;

	@Column(name = "process_key", length = 128)
	private String processKey;

	@Column(name = "start_allowed", nullable = false)
	private Boolean startAllowed;

	@Column(name = "start_variables", length = 1024)
	private String startVariables;

	@Column(name = "decision", length = 16)
	private String decision;

	@Column(name = "signal_name", length = 128)
	private String signalName;

	@Column(name = "created", nullable = false)
	@TimeZoneStorage(NORMALIZE)
	private OffsetDateTime created;

	@Column(name = "delivered_at")
	@TimeZoneStorage(NORMALIZE)
	private OffsetDateTime deliveredAt;

	public static ProcessEventOutboxEntity create() {
		return new ProcessEventOutboxEntity();
	}

	@PrePersist
	void prePersist() {
		created = now().truncatedTo(MICROS);
		if (startAllowed == null) {
			startAllowed = false;
		}
	}

	public String getId() {
		return id;
	}

	public void setId(final String id) {
		this.id = id;
	}

	public ProcessEventOutboxEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public String getMunicipalityId() {
		return municipalityId;
	}

	public void setMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
	}

	public ProcessEventOutboxEntity withMunicipalityId(final String municipalityId) {
		this.municipalityId = municipalityId;
		return this;
	}

	public String getNamespace() {
		return namespace;
	}

	public void setNamespace(final String namespace) {
		this.namespace = namespace;
	}

	public ProcessEventOutboxEntity withNamespace(final String namespace) {
		this.namespace = namespace;
		return this;
	}

	public String getErrandId() {
		return errandId;
	}

	public void setErrandId(final String errandId) {
		this.errandId = errandId;
	}

	public ProcessEventOutboxEntity withErrandId(final String errandId) {
		this.errandId = errandId;
		return this;
	}

	public String getEventType() {
		return eventType;
	}

	public void setEventType(final String eventType) {
		this.eventType = eventType;
	}

	public ProcessEventOutboxEntity withEventType(final String eventType) {
		this.eventType = eventType;
		return this;
	}

	public String getEventSubType() {
		return eventSubType;
	}

	public void setEventSubType(final String eventSubType) {
		this.eventSubType = eventSubType;
	}

	public ProcessEventOutboxEntity withEventSubType(final String eventSubType) {
		this.eventSubType = eventSubType;
		return this;
	}

	public String getProcessKey() {
		return processKey;
	}

	public void setProcessKey(final String processKey) {
		this.processKey = processKey;
	}

	public ProcessEventOutboxEntity withProcessKey(final String processKey) {
		this.processKey = processKey;
		return this;
	}

	public Boolean getStartAllowed() {
		return startAllowed;
	}

	public void setStartAllowed(final Boolean startAllowed) {
		this.startAllowed = startAllowed;
	}

	public ProcessEventOutboxEntity withStartAllowed(final Boolean startAllowed) {
		this.startAllowed = startAllowed;
		return this;
	}

	public String getStartVariables() {
		return startVariables;
	}

	public void setStartVariables(final String startVariables) {
		this.startVariables = startVariables;
	}

	public ProcessEventOutboxEntity withStartVariables(final String startVariables) {
		this.startVariables = startVariables;
		return this;
	}

	public String getDecision() {
		return decision;
	}

	public void setDecision(final String decision) {
		this.decision = decision;
	}

	public ProcessEventOutboxEntity withDecision(final String decision) {
		this.decision = decision;
		return this;
	}

	public String getSignalName() {
		return signalName;
	}

	public void setSignalName(final String signalName) {
		this.signalName = signalName;
	}

	public ProcessEventOutboxEntity withSignalName(final String signalName) {
		this.signalName = signalName;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public ProcessEventOutboxEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	public OffsetDateTime getDeliveredAt() {
		return deliveredAt;
	}

	public void setDeliveredAt(final OffsetDateTime deliveredAt) {
		this.deliveredAt = deliveredAt;
	}

	public ProcessEventOutboxEntity withDeliveredAt(final OffsetDateTime deliveredAt) {
		this.deliveredAt = deliveredAt;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof final ProcessEventOutboxEntity that)) {
			return false;
		}
		return Objects.equals(id, that.id) && Objects.equals(municipalityId, that.municipalityId) && Objects.equals(namespace, that.namespace)
			&& Objects.equals(errandId, that.errandId) && Objects.equals(eventType, that.eventType) && Objects.equals(eventSubType, that.eventSubType)
			&& Objects.equals(processKey, that.processKey) && Objects.equals(startAllowed, that.startAllowed) && Objects.equals(startVariables, that.startVariables)
			&& Objects.equals(decision, that.decision) && Objects.equals(signalName, that.signalName) && Objects.equals(created, that.created)
			&& Objects.equals(deliveredAt, that.deliveredAt);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, municipalityId, namespace, errandId, eventType, eventSubType, processKey, startAllowed, startVariables, decision, signalName, created, deliveredAt);
	}

	@Override
	public String toString() {
		return "ProcessEventOutboxEntity{" +
			"id='" + id + '\'' +
			", municipalityId='" + municipalityId + '\'' +
			", namespace='" + namespace + '\'' +
			", errandId='" + errandId + '\'' +
			", eventType='" + eventType + '\'' +
			", eventSubType='" + eventSubType + '\'' +
			", processKey='" + processKey + '\'' +
			", startAllowed=" + startAllowed +
			", startVariables='" + startVariables + '\'' +
			", decision='" + decision + '\'' +
			", signalName='" + signalName + '\'' +
			", created=" + created +
			", deliveredAt=" + deliveredAt +
			'}';
	}
}
