package se.sundsvall.caremanagement.conversation.spi;

import java.time.OffsetDateTime;
import java.util.List;

public record ConversationMessageView(
	String direction,
	String body,
	String author,
	OffsetDateTime created,
	List<ConversationAttachmentView> attachments) {
}
