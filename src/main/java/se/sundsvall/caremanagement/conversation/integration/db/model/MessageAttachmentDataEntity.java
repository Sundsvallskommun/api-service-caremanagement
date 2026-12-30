package se.sundsvall.caremanagement.conversation.integration.db.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import java.sql.Blob;
import java.util.Objects;

import static jakarta.persistence.GenerationType.IDENTITY;

@Entity
@Table(name = "message_attachment_data")
public class MessageAttachmentDataEntity {

	@Id
	@GeneratedValue(strategy = IDENTITY)
	@Column(name = "id")
	private int id;

	@Column(name = "message_attachment_id", nullable = false, length = 36)
	private String messageAttachmentId;

	@Column(name = "file", columnDefinition = "longblob")
	@Lob
	private Blob file;

	public static MessageAttachmentDataEntity create() {
		return new MessageAttachmentDataEntity();
	}

	public int getId() {
		return id;
	}

	public void setId(final int id) {
		this.id = id;
	}

	public MessageAttachmentDataEntity withId(final int id) {
		this.id = id;
		return this;
	}

	public String getMessageAttachmentId() {
		return messageAttachmentId;
	}

	public void setMessageAttachmentId(final String messageAttachmentId) {
		this.messageAttachmentId = messageAttachmentId;
	}

	public MessageAttachmentDataEntity withMessageAttachmentId(final String messageAttachmentId) {
		this.messageAttachmentId = messageAttachmentId;
		return this;
	}

	public Blob getFile() {
		return file;
	}

	public void setFile(final Blob file) {
		this.file = file;
	}

	public MessageAttachmentDataEntity withFile(final Blob file) {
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
		final MessageAttachmentDataEntity that = (MessageAttachmentDataEntity) o;
		// The blob is left out: comparing it would read the whole longblob.
		return id == that.id && Objects.equals(messageAttachmentId, that.messageAttachmentId);
	}

	@Override
	public int hashCode() {
		return Objects.hash(id, messageAttachmentId);
	}

	@Override
	public String toString() {
		return "MessageAttachmentDataEntity{id='" + id + "', messageAttachmentId='" + messageAttachmentId + "'}";
	}
}
