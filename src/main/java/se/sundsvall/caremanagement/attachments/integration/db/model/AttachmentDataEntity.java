package se.sundsvall.caremanagement.attachments.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import java.sql.Blob;

import static jakarta.persistence.GenerationType.IDENTITY;

@Entity
@Table(name = "attachment_data")
public class AttachmentDataEntity {

	@Id
	@GeneratedValue(strategy = IDENTITY)
	@Column(name = "id")
	private int id;

	@Column(name = "file", columnDefinition = "longblob")
	@Lob
	private Blob file;

	public static AttachmentDataEntity create() {
		return new AttachmentDataEntity();
	}

	public int getId() {
		return id;
	}

	public void setId(final int id) {
		this.id = id;
	}

	public AttachmentDataEntity withId(final int id) {
		this.id = id;
		return this;
	}

	public Blob getFile() {
		return file;
	}

	public void setFile(final Blob file) {
		this.file = file;
	}

	public AttachmentDataEntity withFile(final Blob file) {
		this.file = file;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (o == null || getClass() != o.getClass()) {
			return false;
		}
		final AttachmentDataEntity that = (AttachmentDataEntity) o;
		// The blob is left out so comparing never reads the longblob; an unsaved row (id 0) equals only itself.
		return id != 0 && id == that.id;
	}

	@Override
	public int hashCode() {
		// Class-based: the id is 0 until persisted, so an id-based hash would change on save.
		return getClass().hashCode();
	}

	@Override
	public String toString() {
		return "AttachmentDataEntity{id='" + id + "'}";
	}
}
