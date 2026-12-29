package se.sundsvall.caremanagement.conversation.spi;

import java.time.OffsetDateTime;

public record ConversationAttachment(
	String id,
	String messageId,
	String fileName,
	String mimeType,
	Integer fileSize,
	OffsetDateTime created,
	String senderRole) {}
