package se.sundsvall.caremanagement.lifecare.service;

import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

public record AttachmentUpload(String documentType, String documentSenderType, String title, String senderName, String fileName, byte[] content) {

	@Override
	public boolean equals(final Object obj) {
		if (this == obj) {
			return true;
		}
		if (!(obj instanceof final AttachmentUpload other)) {
			return false;
		}
		return Objects.equals(documentType, other.documentType)
			&& Objects.equals(documentSenderType, other.documentSenderType)
			&& Objects.equals(title, other.title)
			&& Objects.equals(senderName, other.senderName)
			&& Objects.equals(fileName, other.fileName)
			&& Arrays.equals(content, other.content);
	}

	@Override
	public int hashCode() {
		return Objects.hash(documentType, documentSenderType, title, senderName, fileName, Arrays.hashCode(content));
	}

	@Override
	public String toString() {
		// Content by length only: PDF bytes must never reach a log line.
		return "AttachmentUpload[documentType=%s, documentSenderType=%s, title=%s, senderName=%s, fileName=%s, content=%d bytes]"
			.formatted(documentType, documentSenderType, title, senderName, fileName, Optional.ofNullable(content).map(bytes -> bytes.length).orElse(0));
	}
}
