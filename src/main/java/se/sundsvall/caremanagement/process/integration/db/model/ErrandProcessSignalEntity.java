package se.sundsvall.caremanagement.process.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.OffsetDateTime;
import java.util.Objects;
import org.hibernate.annotations.TimeZoneStorage;

import static java.time.OffsetDateTime.now;
import static java.time.temporal.ChronoUnit.MICROS;
import static org.hibernate.annotations.TimeZoneStorageType.NORMALIZE;

/**
 * A signal a process instance waits for from a caseworker right now. Every report replaces the rows of its instance.
 */
@Entity
@Table(name = "errand_process_signal",
	uniqueConstraints = {
		@UniqueConstraint(name = "uq_errand_process_signal_process_name", columnNames = {
			"errand_process_id", "name"
		})
	})
public class ErrandProcessSignalEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	@Column(name = "id", length = 36)
	private String id;

	@Column(name = "errand_process_id", nullable = false, length = 36)
	private String errandProcessId;

	/** Compared byte for byte, trailing spaces included, as the process engine compares message names. */
	@Column(name = "name", nullable = false, length = 128, columnDefinition = "varchar(128) character set utf8mb4 collate utf8mb4_nopad_bin")
	private String name;

	@Column(name = "label", length = 255)
	private String label;

	@Column(name = "sort_order", nullable = false)
	private int sortOrder;

	@Column(name = "created", nullable = false)
	@TimeZoneStorage(NORMALIZE)
	private OffsetDateTime created;

	public static ErrandProcessSignalEntity create() {
		return new ErrandProcessSignalEntity();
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

	public ErrandProcessSignalEntity withId(final String id) {
		this.id = id;
		return this;
	}

	public String getErrandProcessId() {
		return errandProcessId;
	}

	public void setErrandProcessId(final String errandProcessId) {
		this.errandProcessId = errandProcessId;
	}

	public ErrandProcessSignalEntity withErrandProcessId(final String errandProcessId) {
		this.errandProcessId = errandProcessId;
		return this;
	}

	public String getName() {
		return name;
	}

	public void setName(final String name) {
		this.name = name;
	}

	public ErrandProcessSignalEntity withName(final String name) {
		this.name = name;
		return this;
	}

	public String getLabel() {
		return label;
	}

	public void setLabel(final String label) {
		this.label = label;
	}

	public ErrandProcessSignalEntity withLabel(final String label) {
		this.label = label;
		return this;
	}

	public int getSortOrder() {
		return sortOrder;
	}

	public void setSortOrder(final int sortOrder) {
		this.sortOrder = sortOrder;
	}

	public ErrandProcessSignalEntity withSortOrder(final int sortOrder) {
		this.sortOrder = sortOrder;
		return this;
	}

	public OffsetDateTime getCreated() {
		return created;
	}

	public void setCreated(final OffsetDateTime created) {
		this.created = created;
	}

	public ErrandProcessSignalEntity withCreated(final OffsetDateTime created) {
		this.created = created;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof final ErrandProcessSignalEntity that)) {
			return false;
		}
		return sortOrder == that.sortOrder && Objects.equals(id, that.id) && Objects.equals(errandProcessId, that.errandProcessId) && Objects.equals(name, that.name)
			&& Objects.equals(label, that.label) && Objects.equals(created, that.created);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, errandProcessId, name, label, sortOrder, created);
	}

	@Override
	public String toString() {
		return "ErrandProcessSignalEntity{" +
			"id='" + id + '\'' +
			", errandProcessId='" + errandProcessId + '\'' +
			", name='" + name + '\'' +
			", label='" + label + '\'' +
			", sortOrder=" + sortOrder +
			", created=" + created +
			'}';
	}
}
