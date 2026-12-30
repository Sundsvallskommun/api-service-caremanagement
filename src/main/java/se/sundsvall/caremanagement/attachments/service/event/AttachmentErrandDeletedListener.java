package se.sundsvall.caremanagement.attachments.service.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.attachments.integration.db.AttachmentRepository;
import se.sundsvall.caremanagement.core.service.event.ErrandDeleted;

/**
 * Deletes through deleteAll(entities), not a bulk delete: only entity removal cascades to the attachment_data
 * blobs, since the database cascade runs from attachment_data to attachment.
 */
@Component
class AttachmentErrandDeletedListener {

	private final AttachmentRepository attachmentRepository;

	AttachmentErrandDeletedListener(final AttachmentRepository attachmentRepository) {
		this.attachmentRepository = attachmentRepository;
	}

	@ApplicationModuleListener
	void deleteAttachmentsForErrand(final ErrandDeleted event) {
		attachmentRepository.deleteAll(attachmentRepository.findByErrandId(event.errandId()));
	}
}
