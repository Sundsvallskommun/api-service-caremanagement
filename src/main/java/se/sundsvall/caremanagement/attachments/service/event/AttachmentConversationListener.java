package se.sundsvall.caremanagement.attachments.service.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.attachments.service.AttachmentService;
import se.sundsvall.caremanagement.conversation.service.event.MessageCreated;
import se.sundsvall.caremanagement.conversation.spi.Direction;

@Component
class AttachmentConversationListener {

	private final AttachmentService attachmentService;

	AttachmentConversationListener(final AttachmentService attachmentService) {
		this.attachmentService = attachmentService;
	}

	@ApplicationModuleListener
	void regenerateCombinedPdfOnInboundAttachments(final MessageCreated event) {
		if (Direction.INBOUND.name().equals(event.direction()) && event.hasAttachments()) {
			attachmentService.regenerateClientAttachmentPdf(event.municipalityId(), event.namespace(), event.errandId());
		}
	}
}
