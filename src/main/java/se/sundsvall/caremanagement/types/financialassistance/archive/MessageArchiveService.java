package se.sundsvall.caremanagement.types.financialassistance.archive;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.attachments.service.AttachmentService;
import se.sundsvall.caremanagement.conversation.spi.ConversationMessageView;
import se.sundsvall.caremanagement.conversation.spi.ConversationThreadQueryService;
import se.sundsvall.caremanagement.core.api.model.Errand;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.decisions.api.model.Decision;
import se.sundsvall.caremanagement.decisions.service.DecisionService;
import se.sundsvall.caremanagement.lifecare.service.ActualisationService;
import se.sundsvall.caremanagement.lifecare.service.AttachmentUpload;
import se.sundsvall.caremanagement.shared.SourceFile;
import se.sundsvall.caremanagement.types.financialassistance.service.HouseholdPartyService;

import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_CLOSED;

@Service
public class MessageArchiveService {

	private static final Logger LOG = LoggerFactory.getLogger(MessageArchiveService.class);

	private static final String ACTUALISATION_DECISION_TYPE = "ACTUALISATION";
	private static final String PDF_MIME_TYPE = "application/pdf";
	private static final String PDF_EXTENSION = ".pdf";
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

	private final ErrandService errandService;
	private final ConversationThreadQueryService conversationThreadQueryService;
	private final DecisionService decisionService;
	private final AttachmentService attachmentService;
	private final ActualisationService actualisationService;
	private final HouseholdPartyService householdPartyService;
	private final MessageArchiveProperties properties;

	MessageArchiveService(final ErrandService errandService, final ConversationThreadQueryService conversationThreadQueryService,
		final DecisionService decisionService, final AttachmentService attachmentService, final ActualisationService actualisationService,
		final HouseholdPartyService householdPartyService, final MessageArchiveProperties properties) {
		this.errandService = errandService;
		this.conversationThreadQueryService = conversationThreadQueryService;
		this.decisionService = decisionService;
		this.attachmentService = attachmentService;
		this.actualisationService = actualisationService;
		this.householdPartyService = householdPartyService;
		this.properties = properties;
	}

	public void archiveClosedErrands() {
		final var cutoff = now(systemDefault()).minusDays(properties.daysAfterClose());
		final var candidates = errandService.findByStatusTouchedBefore(properties.municipalityId(), properties.namespace(), STATUS_CLOSED, cutoff);

		LOG.info("Message archive: {} closed errand(s) eligible for archiving (closed on or before {})", candidates.size(), cutoff);
		candidates.forEach(errand -> archiveOne(properties.municipalityId(), errand));
	}

	private void archiveOne(final String municipalityId, final Errand errand) {
		try {
			if (attachmentService.messageHistoryExists(errand.getId())) {
				return;
			}

			final var thread = conversationThreadQueryService.threadForErrand(errand.getId());
			if (thread.isEmpty()) {
				LOG.info("No conversation to archive for errand {}", errand.getErrandNumber());
				return;
			}

			if (!ThreadAttachments.hasApplicantMessage(thread)) {
				LOG.info("No applicant message in the conversation for errand {} - nothing to archive", errand.getErrandNumber());
				return;
			}

			final var actualisationId = resolveActualisationId(errand);
			if (actualisationId.isEmpty()) {
				LOG.warn("Skipping errand {} - no Lifecare actualisation id recorded, cannot upload the message history", errand.getErrandNumber());
				return;
			}

			final var applicantPartyId = householdPartyService.household(errand.getMunicipalityId(), errand.getNamespace(), errand.getId()).applicantPartyId()
				.filter(StringUtils::hasText);
			if (applicantPartyId.isEmpty()) {
				LOG.warn("Skipping errand {} - no applicant partyId, cannot upload the message history", errand.getErrandNumber());
				return;
			}

			final var pdf = assemble(errand.getErrandNumber(), thread);
			final var fileName = fileName(errand.getErrandNumber(), thread);
			final var title = fileName.substring(0, fileName.length() - PDF_EXTENSION.length());

			// The marker is written before the upload, so a failed upload is never retried into a duplicate Lifecare document.
			attachmentService.createMessageHistoryAttachment(errand.getMunicipalityId(), errand.getNamespace(), errand.getId(), fileName, pdf);

			actualisationService.uploadAttachment(municipalityId, errand.getId(), applicantPartyId.get(), actualisationId.get(),
				new AttachmentUpload(properties.lifecareDocumentType(), properties.lifecareDocumentSenderType(), title, properties.lifecareSenderName(), fileName, pdf));

			LOG.info("Archived message history for errand {} ({} message(s)) to Lifecare actualisation {}", errand.getErrandNumber(), thread.size(), actualisationId.get());
		} catch (final Exception e) {
			// The exception type only: its message may echo citizen correspondence.
			LOG.error("Failed to archive message history for errand {} ({})", errand.getErrandNumber(), e.getClass().getSimpleName());
		}
	}

	private byte[] assemble(final String errandNumber, final List<ConversationMessageView> thread) {
		final var attachments = ThreadAttachments.flatten(thread);

		final var sources = new ArrayList<SourceFile>();
		sources.add(new SourceFile("meddelanden.pdf", PDF_MIME_TYPE, MessageHistoryPdfRenderer.renderMessages(errandNumber, thread, attachments)));
		attachments.forEach(attachment -> {
			sources.add(new SourceFile("bilaga-%d-rubrik.pdf".formatted(attachment.number()), PDF_MIME_TYPE, MessageHistoryPdfRenderer.renderSeparator(attachment)));
			sources.add(new SourceFile(attachment.fileName(), attachment.mimeType(), attachment.content()));
		});

		return attachmentService.combineToPdf(sources);
	}

	private String fileName(final String errandNumber, final List<ConversationMessageView> thread) {
		final var first = date(thread.getFirst().created());
		final var last = date(thread.getLast().created());
		return "%s_%s_%s--%s%s".formatted(properties.documentLabel(), errandNumber, first, last, PDF_EXTENSION);
	}

	private static String date(final OffsetDateTime timestamp) {
		return Optional.ofNullable(timestamp).map(value -> value.atZoneSameInstant(ZoneId.systemDefault()).format(DATE)).orElse("");
	}

	private Optional<Integer> resolveActualisationId(final Errand errand) {
		return decisionService.readAll(errand.getMunicipalityId(), errand.getNamespace(), errand.getId()).stream()
			.filter(decision -> ACTUALISATION_DECISION_TYPE.equals(decision.getDecisionType()))
			.map(Decision::getValue)
			.filter(StringUtils::hasText)
			.map(MessageArchiveService::parseId)
			.flatMap(Optional::stream)
			.findFirst();
	}

	private static Optional<Integer> parseId(final String value) {
		try {
			return Optional.of(Integer.valueOf(value.trim()));
		} catch (final NumberFormatException e) {
			return Optional.empty();
		}
	}
}
