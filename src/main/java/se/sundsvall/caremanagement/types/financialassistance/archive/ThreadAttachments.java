package se.sundsvall.caremanagement.types.financialassistance.archive;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import se.sundsvall.caremanagement.conversation.spi.ConversationMessageView;

final class ThreadAttachments {

	static final String INBOUND = "INBOUND";
	static final String ROLE_APPLICANT = "Sökande";
	static final String ROLE_CASEWORKER = "Handläggare";

	private ThreadAttachments() {}

	static boolean hasApplicantMessage(final List<ConversationMessageView> thread) {
		return thread.stream().anyMatch(message -> INBOUND.equals(message.direction()));
	}

	// Never compared or hashed, so content-aware equals/hashCode/toString would be dead code.
	@SuppressWarnings("java:S6218")
	record NumberedAttachment(int number, int messageIndex, String role, OffsetDateTime created, String fileName, String mimeType, byte[] content) {}

	static String role(final String direction) {
		if (INBOUND.equals(direction)) {
			return ROLE_APPLICANT;
		}
		return ROLE_CASEWORKER;
	}

	static List<NumberedAttachment> flatten(final List<ConversationMessageView> thread) {
		final var attachments = new ArrayList<NumberedAttachment>();
		var number = 0;
		for (var messageIndex = 0; messageIndex < thread.size(); messageIndex++) {
			final var message = thread.get(messageIndex);
			// Caseworker attachments are already in Lifecare, so only the applicant's are appended.
			if (!INBOUND.equals(message.direction())) {
				continue;
			}
			for (final var attachment : message.attachments()) {
				attachments.add(new NumberedAttachment(++number, messageIndex, ROLE_APPLICANT, message.created(), attachment.fileName(), attachment.mimeType(), attachment.content()));
			}
		}
		return attachments;
	}
}
