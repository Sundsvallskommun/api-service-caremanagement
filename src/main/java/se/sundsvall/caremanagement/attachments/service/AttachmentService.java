package se.sundsvall.caremanagement.attachments.service;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StreamUtils;
import org.springframework.web.multipart.MultipartFile;
import se.sundsvall.caremanagement.attachments.api.model.Attachment;
import se.sundsvall.caremanagement.attachments.integration.db.AttachmentRepository;
import se.sundsvall.caremanagement.attachments.integration.db.model.AttachmentEntity;
import se.sundsvall.caremanagement.attachments.service.mapper.AttachmentMapper;
import se.sundsvall.caremanagement.conversation.spi.ConversationAttachmentQueryService;
import se.sundsvall.caremanagement.conversation.spi.Direction;
import se.sundsvall.caremanagement.core.api.model.Errand;
import se.sundsvall.caremanagement.core.spi.ErrandQueryService;
import se.sundsvall.caremanagement.shared.SourceFile;
import se.sundsvall.dept44.problem.Problem;

import static java.util.Comparator.nullsLast;
import static java.util.Optional.ofNullable;
import static org.springframework.http.HttpHeaders.CONTENT_DISPOSITION;
import static org.springframework.http.HttpHeaders.CONTENT_TYPE;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.MediaType.APPLICATION_PDF_VALUE;
import static se.sundsvall.caremanagement.attachments.service.mapper.AttachmentMapper.toAttachment;
import static se.sundsvall.caremanagement.attachments.service.mapper.AttachmentMapper.toAttachmentEntity;
import static se.sundsvall.caremanagement.attachments.service.mapper.AttachmentMapper.toAttachmentList;

@Service
@Transactional
public class AttachmentService {

	private static final String ERRAND_NOT_FOUND_MESSAGE = "No errand with id '%s' found in namespace '%s' for municipality id '%s'";
	private static final String ATTACHMENT_NOT_FOUND_MESSAGE = "No attachment with id '%s' found on errand '%s' in namespace '%s' for municipality id '%s'";
	private static final String CASE_DATA_ALREADY_EXISTS_MESSAGE = "A case-data (ärendeuppgifter) attachment already exists on errand '%s' in namespace '%s' for municipality id '%s'";
	private static final String STREAM_ERROR_MESSAGE = "%s occurred when copying file with attachment id '%s' to response: %s";
	private static final String READ_ERROR_MESSAGE = "Could not read input stream: %s";

	private static final String COMBINED_PDF_FILE_NAME = "sammanstallning.pdf";
	private static final String CLIENT_PDF_FILE_NAME = "klientbilagor.pdf";

	private static final String DOCUMENT_TYPE_APPLICATION = "APPLICATION";
	private static final String DOCUMENT_TYPE_CONVERSATION = "CONVERSATION";
	private static final String DOCUMENT_TYPE_GENERATED = "GENERATED";
	private static final String DOCUMENT_TYPE_ERRAND = "ERRAND";
	private static final String DOCUMENT_TYPE_CASE_DATA = "CASE_DATA";
	private static final String DOCUMENT_TYPE_MESSAGE_HISTORY = "MESSAGE_HISTORY";
	private static final String CASE_DATA_FILE_EXTENSION = ".pdf";
	private static final String MESSAGE_HISTORY_ALREADY_EXISTS_MESSAGE = "A message-history attachment already exists on errand '%s' in namespace '%s' for municipality id '%s'";
	private static final String SENDER_CLIENT = Direction.INBOUND.role();

	private final ErrandQueryService errandQueryService;
	private final AttachmentRepository attachmentRepository;
	private final ConversationAttachmentQueryService conversationAttachmentQueryService;

	AttachmentService(final ErrandQueryService errandQueryService, final AttachmentRepository attachmentRepository,
		final ConversationAttachmentQueryService conversationAttachmentQueryService) {
		this.errandQueryService = errandQueryService;
		this.attachmentRepository = attachmentRepository;
		this.conversationAttachmentQueryService = conversationAttachmentQueryService;
	}

	public String createAttachment(final String municipalityId, final String namespace, final String errandId, final String documentType, final MultipartFile file) {
		final var errand = getErrand(municipalityId, namespace, errandId);
		final var resolvedDocumentType = ofNullable(documentType).orElse(DOCUMENT_TYPE_ERRAND);

		if (DOCUMENT_TYPE_CASE_DATA.equals(resolvedDocumentType)) {
			lockErrand(municipalityId, namespace, errandId);
			if (attachmentRepository.existsByErrandIdAndDocumentType(errandId, DOCUMENT_TYPE_CASE_DATA)) {
				throw Problem.valueOf(BAD_REQUEST, CASE_DATA_ALREADY_EXISTS_MESSAGE.formatted(errandId, namespace, municipalityId));
			}
		}

		final var entity = toAttachmentEntity(errandId, namespace, municipalityId, resolvedDocumentType, null, file);
		if (DOCUMENT_TYPE_CASE_DATA.equals(resolvedDocumentType)) {
			entity.setFileName(errand.getErrandNumber() + CASE_DATA_FILE_EXTENSION);
		}

		return attachmentRepository.save(entity).getId();
	}

	public String createCaseDataAttachment(final String municipalityId, final String namespace, final String errandId, final MultipartFile file) {
		return createAttachment(municipalityId, namespace, errandId, DOCUMENT_TYPE_CASE_DATA, file);
	}

	@Transactional(readOnly = true)
	public boolean applicationAttachmentsExist(final String errandId) {
		return attachmentRepository.existsByErrandIdAndDocumentType(errandId, DOCUMENT_TYPE_APPLICATION);
	}

	@Transactional(readOnly = true)
	public boolean messageHistoryExists(final String errandId) {
		return attachmentRepository.existsByErrandIdAndDocumentType(errandId, DOCUMENT_TYPE_MESSAGE_HISTORY);
	}

	public String createMessageHistoryAttachment(final String municipalityId, final String namespace, final String errandId, final String fileName, final byte[] content) {
		lockErrand(municipalityId, namespace, errandId);
		if (attachmentRepository.existsByErrandIdAndDocumentType(errandId, DOCUMENT_TYPE_MESSAGE_HISTORY)) {
			throw Problem.valueOf(BAD_REQUEST, MESSAGE_HISTORY_ALREADY_EXISTS_MESSAGE.formatted(errandId, namespace, municipalityId));
		}

		final var entity = toAttachmentEntity(errandId, namespace, municipalityId, DOCUMENT_TYPE_MESSAGE_HISTORY, null, new SourceFile(fileName, APPLICATION_PDF_VALUE, content));
		return attachmentRepository.save(entity).getId();
	}

	public byte[] combineToPdf(final List<SourceFile> sources) {
		return PdfCombiner.combine(sources);
	}

	public List<String> storeAndCombine(final String municipalityId, final String namespace, final String errandId, final List<MultipartFile> files) {
		ensureErrandExists(municipalityId, namespace, errandId);

		final var sources = files.stream().map(AttachmentService::toSourceFile).toList();

		final var ids = new ArrayList<String>();
		sources.forEach(source -> ids.add(attachmentRepository
			.save(toAttachmentEntity(errandId, namespace, municipalityId, DOCUMENT_TYPE_APPLICATION, SENDER_CLIENT, source))
			.getId()));

		final var combined = PdfCombiner.combine(sources);
		ids.add(attachmentRepository
			.save(toAttachmentEntity(errandId, namespace, municipalityId, DOCUMENT_TYPE_GENERATED, SENDER_CLIENT, new SourceFile(COMBINED_PDF_FILE_NAME, APPLICATION_PDF_VALUE, combined)))
			.getId());

		return ids;
	}

	public void regenerateClientAttachmentPdf(final String municipalityId, final String namespace, final String errandId) {
		// Lock before the read, so two concurrent conversation events cannot each insert a consolidation.
		lockErrand(municipalityId, namespace, errandId);

		final var contents = conversationAttachmentQueryService.clientAttachmentContentsForErrand(errandId);
		if (contents.isEmpty()) {
			return;
		}

		final var combined = PdfCombiner.combine(contents);
		final var rebuilt = toAttachmentEntity(errandId, namespace, municipalityId, DOCUMENT_TYPE_CONVERSATION, SENDER_CLIENT, new SourceFile(CLIENT_PDF_FILE_NAME, APPLICATION_PDF_VALUE, combined));

		attachmentRepository.findFirstByErrandIdAndFileNameAndDocumentType(errandId, CLIENT_PDF_FILE_NAME, DOCUMENT_TYPE_CONVERSATION)
			.ifPresentOrElse(existing -> {
				existing.getAttachmentData().setFile(rebuilt.getAttachmentData().getFile());
				existing.setFileSize(rebuilt.getFileSize());
				attachmentRepository.save(existing);
			}, () -> attachmentRepository.save(rebuilt));
	}

	@Transactional(readOnly = true)
	public List<Attachment> readAttachments(final String municipalityId, final String namespace, final String errandId, final String documentType, final String senderRole) {
		ensureErrandExists(municipalityId, namespace, errandId);

		final var errandAttachments = toAttachmentList(attachmentRepository.findByErrandId(errandId)).stream();
		final var conversationAttachments = conversationAttachmentQueryService.listForErrand(errandId).stream()
			.map(AttachmentMapper::toAttachment);

		return Stream.concat(errandAttachments, conversationAttachments)
			.filter(attachment -> documentType == null || documentType.equals(attachment.getDocumentType()))
			.filter(attachment -> senderRole == null || senderRole.equals(attachment.getSenderRole()))
			.sorted(Comparator.comparing(Attachment::getCreated, nullsLast(Comparator.naturalOrder())))
			.toList();
	}

	@Transactional(readOnly = true)
	public Attachment readAttachment(final String municipalityId, final String namespace, final String errandId, final String attachmentId) {
		return toAttachment(findAttachment(municipalityId, namespace, errandId, attachmentId));
	}

	public void streamAttachmentFile(final String municipalityId, final String namespace, final String errandId, final String attachmentId, final HttpServletResponse response) {
		final var attachment = findAttachment(municipalityId, namespace, errandId, attachmentId);
		try (final var in = attachment.getAttachmentData().getFile().getBinaryStream()) {
			response.addHeader(CONTENT_TYPE, attachment.getMimeType());
			response.addHeader(CONTENT_DISPOSITION, "attachment; filename=\"" + attachment.getFileName() + "\"");
			ofNullable(attachment.getFileSize()).ifPresent(response::setContentLength);
			StreamUtils.copy(in, response.getOutputStream());
		} catch (final IOException | SQLException exception) {
			throw Problem.valueOf(INTERNAL_SERVER_ERROR, STREAM_ERROR_MESSAGE.formatted(exception.getClass().getSimpleName(), attachment.getId(), exception.getMessage()));
		}
	}

	public void deleteAttachment(final String municipalityId, final String namespace, final String errandId, final String attachmentId) {
		final var entity = findAttachment(municipalityId, namespace, errandId, attachmentId);
		attachmentRepository.delete(entity);
	}

	private static SourceFile toSourceFile(final MultipartFile file) {
		try {
			return new SourceFile(file.getOriginalFilename(), file.getContentType(), file.getBytes());
		} catch (final IOException ioException) {
			throw Problem.valueOf(BAD_REQUEST, READ_ERROR_MESSAGE.formatted(ioException.getMessage()));
		}
	}

	private void ensureErrandExists(final String municipalityId, final String namespace, final String errandId) {
		getErrand(municipalityId, namespace, errandId);
	}

	/** Serializes the one-per-errand check-then-insert guards (CASE_DATA, MESSAGE_HISTORY, client PDF). */
	private void lockErrand(final String municipalityId, final String namespace, final String errandId) {
		if (!errandQueryService.existsWithLock(municipalityId, namespace, errandId)) {
			throw Problem.valueOf(NOT_FOUND, ERRAND_NOT_FOUND_MESSAGE.formatted(errandId, namespace, municipalityId));
		}
	}

	private Errand getErrand(final String municipalityId, final String namespace, final String errandId) {
		return errandQueryService.findErrand(municipalityId, namespace, errandId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, ERRAND_NOT_FOUND_MESSAGE.formatted(errandId, namespace, municipalityId)));
	}

	private AttachmentEntity findAttachment(final String municipalityId, final String namespace, final String errandId, final String attachmentId) {
		return attachmentRepository.findByNamespaceAndMunicipalityIdAndErrandIdAndId(namespace, municipalityId, errandId, attachmentId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, ATTACHMENT_NOT_FOUND_MESSAGE.formatted(attachmentId, errandId, namespace, municipalityId)));
	}
}
