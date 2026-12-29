package se.sundsvall.caremanagement.conversation.spi;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.conversation.integration.db.MessageAttachmentDataRepository;
import se.sundsvall.caremanagement.conversation.integration.db.MessageAttachmentRepository;
import se.sundsvall.caremanagement.conversation.integration.db.model.MessageAttachmentEntity;
import se.sundsvall.caremanagement.shared.SourceFile;
import se.sundsvall.dept44.problem.Problem;

import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;

// Content is read into byte[] inside this transaction, so no Blob leaves the module.
@Service
public class ConversationAttachmentQueryService {

	private static final String READ_ERROR_MESSAGE = "Could not read conversation attachment content for attachment id '%s': %s";

	private final MessageAttachmentRepository attachmentRepository;
	private final MessageAttachmentDataRepository attachmentDataRepository;

	ConversationAttachmentQueryService(final MessageAttachmentRepository attachmentRepository,
		final MessageAttachmentDataRepository attachmentDataRepository) {
		this.attachmentRepository = attachmentRepository;
		this.attachmentDataRepository = attachmentDataRepository;
	}

	@Transactional(readOnly = true)
	public List<ConversationAttachment> listForErrand(final String errandId) {
		return attachmentRepository.findByErrandIdOrderByCreatedAsc(errandId).stream()
			.map(ConversationAttachmentQueryService::toConversationAttachment)
			.toList();
	}

	@Transactional(readOnly = true)
	public List<SourceFile> clientAttachmentContentsForErrand(final String errandId) {
		return attachmentRepository.findByErrandIdOrderByCreatedAsc(errandId).stream()
			.filter(attachment -> Direction.INBOUND.role().equals(attachment.getSenderRole()))
			.map(this::toContent)
			.filter(Objects::nonNull)
			.toList();
	}

	private SourceFile toContent(final MessageAttachmentEntity attachment) {
		return attachmentDataRepository.findByMessageAttachmentId(attachment.getId())
			.map(data -> {
				try (final var in = data.getFile().getBinaryStream()) {
					final var content = in.readAllBytes();
					return new SourceFile(attachment.getFileName(), attachment.getMimeType(), content);
				} catch (final SQLException | IOException exception) {
					throw Problem.valueOf(INTERNAL_SERVER_ERROR, READ_ERROR_MESSAGE.formatted(attachment.getId(), exception.getMessage()));
				}
			})
			.orElse(null);
	}

	private static ConversationAttachment toConversationAttachment(final MessageAttachmentEntity entity) {
		return new ConversationAttachment(
			entity.getId(),
			entity.getMessageId(),
			entity.getFileName(),
			entity.getMimeType(),
			entity.getFileSize(),
			entity.getCreated(),
			entity.getSenderRole());
	}
}
