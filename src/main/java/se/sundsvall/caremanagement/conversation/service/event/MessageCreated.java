package se.sundsvall.caremanagement.conversation.service.event;

import java.time.OffsetDateTime;

// Carries no message body: the body never leaves the in-app thread.
public record MessageCreated(
	String messageId,
	String municipalityId,
	String namespace,
	String errandId,
	String direction,
	String author,
	boolean hasAttachments,
	OffsetDateTime timestamp) {}
