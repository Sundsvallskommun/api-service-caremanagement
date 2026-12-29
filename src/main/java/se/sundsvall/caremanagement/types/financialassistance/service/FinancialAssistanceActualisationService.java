package se.sundsvall.caremanagement.types.financialassistance.service;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import se.sundsvall.caremanagement.core.api.model.PatchErrand;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.decisions.api.model.Decision;
import se.sundsvall.caremanagement.decisions.service.DecisionService;
import se.sundsvall.caremanagement.lifecare.service.ActualisationService;
import se.sundsvall.caremanagement.lifecare.service.AttachmentUpload;
import se.sundsvall.caremanagement.lifecare.service.model.ActualisationSummary;
import se.sundsvall.caremanagement.process.service.ProcessServiceSender;
import se.sundsvall.caremanagement.types.financialassistance.api.model.Actualisation;
import se.sundsvall.caremanagement.types.financialassistance.api.model.ArchiveActualisationRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.RecordActualisationRequest;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.dept44.problem.Problem;

import static java.util.Optional.ofNullable;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
@Transactional
public class FinancialAssistanceActualisationService {

	private static final String ACTUALISATION_TYPE = "ACTUALISATION";
	private static final String CREATED_BY = "drakel";

	private static final int ACTUALISATION_LOOKBACK_MONTHS = 24;
	// Lifecare takes catalogue ids here, not code words: 1 is "Inkommen handling" and "Den enskilde".
	private static final String DEFAULT_ARCHIVE_DOCUMENT_TYPE = "1";
	private static final String DEFAULT_ARCHIVE_DOCUMENT_SENDER_TYPE = "1";
	private static final String DEFAULT_ARCHIVE_SENDER_NAME = "Draken";
	private static final String ACTUALISATION_NOT_FOUND_MESSAGE = "No Lifecare actualisation '%s' found for the given applicant";
	private static final String ACTUALISATION_RECORDED_MESSAGE = "Actualisation created in Lifecare (id %d).";
	private static final String NOT_PW_DRAKEL_MESSAGE = "Only pw-drakel may record the actualisation of an errand";
	private static final String NOT_FINANCIAL_ASSISTANCE_MESSAGE = "Errand '%s' is not a financial assistance errand";
	private static final String OTHER_ACTUALISATION_RECORDED_MESSAGE = "Errand '%s' already has Lifecare actualisation %d recorded";
	private static final String ACTUALISATION_HELD_BY_OTHER_ERRAND_MESSAGE = "Lifecare actualisation %d is recorded on another errand";

	private final ActualisationService actualisationService;
	private final DecisionService decisionService;
	private final ErrandService errandService;
	private final FinancialAssistanceRepository financialAssistanceRepository;

	FinancialAssistanceActualisationService(final ActualisationService actualisationService, final DecisionService decisionService,
		final ErrandService errandService, final FinancialAssistanceRepository financialAssistanceRepository) {
		this.actualisationService = actualisationService;
		this.decisionService = decisionService;
		this.errandService = errandService;
		this.financialAssistanceRepository = financialAssistanceRepository;
	}

	public void writeBackActualisation(final String municipalityId, final String namespace, final String errandId, final RecordActualisationRequest request) {
		if (!ProcessServiceSender.isPwDrakel()) {
			throw Problem.valueOf(FORBIDDEN, NOT_PW_DRAKEL_MESSAGE);
		}

		final var actualisationId = request.getActualisationId();
		final var recorded = recordedActualisationId(municipalityId, namespace, errandId);
		if (financialAssistanceRepository.findByErrandId(errandId).isEmpty()) {
			throw Problem.valueOf(NOT_FOUND, NOT_FINANCIAL_ASSISTANCE_MESSAGE.formatted(errandId));
		}
		// A repeat writes nothing, so a retry cannot undo a reassignment the caseworker made since.
		if (recorded.filter(actualisationId::equals).isPresent()) {
			return;
		}
		if (recorded.isPresent()) {
			throw Problem.valueOf(CONFLICT, OTHER_ACTUALISATION_RECORDED_MESSAGE.formatted(errandId, recorded.get()));
		}
		if (decisionService.existsOnAnotherErrand(ACTUALISATION_TYPE, String.valueOf(actualisationId), errandId)) {
			throw Problem.valueOf(CONFLICT, ACTUALISATION_HELD_BY_OTHER_ERRAND_MESSAGE.formatted(actualisationId));
		}

		addActualisationDecision(municipalityId, namespace, errandId, actualisationId, ACTUALISATION_RECORDED_MESSAGE.formatted(actualisationId));
		ofNullable(request.getServiceId())
			.ifPresent(serviceId -> financialAssistanceRepository.updateLifecareServiceId(errandId, serviceId));
		ofNullable(request.getAssignedUserId()).filter(StringUtils::hasText)
			.ifPresent(assignedUserId -> errandService.updateErrand(municipalityId, namespace, errandId, PatchErrand.create().withAssignedUserId(assignedUserId)));
	}

	private Optional<Integer> recordedActualisationId(final String municipalityId, final String namespace, final String errandId) {
		return decisionService.readAll(municipalityId, namespace, errandId).stream()
			.filter(decision -> ACTUALISATION_TYPE.equals(decision.getDecisionType()))
			.map(Decision::getValue)
			.filter(StringUtils::hasText)
			.map(FinancialAssistanceActualisationService::parseId)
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

	private void addActualisationDecision(final String municipalityId, final String namespace, final String errandId, final Integer actualisationId, final String description) {
		decisionService.create(municipalityId, namespace, errandId, Decision.create()
			.withDecisionType(ACTUALISATION_TYPE)
			.withValue(String.valueOf(actualisationId))
			.withDescription(description)
			.withCreatedBy(CREATED_BY));
	}

	@Transactional(readOnly = true)
	public List<Actualisation> listActualisations(final String municipalityId, final String partyId, final LocalDate from, final LocalDate to) {
		return actualisationsFor(municipalityId, null, partyId, from, to);
	}

	private List<Actualisation> actualisationsFor(final String municipalityId, final String errandId, final String partyId, final LocalDate from, final LocalDate to) {
		final var toDate = ofNullable(to).orElseGet(LocalDate::now);
		final var fromDate = ofNullable(from).orElseGet(() -> toDate.minusMonths(ACTUALISATION_LOOKBACK_MONTHS));

		return actualisationService.listActualisations(municipalityId, errandId, partyId, fromDate, toDate).stream()
			.map(FinancialAssistanceActualisationService::toActualisation)
			.toList();
	}

	public void archiveToActualisation(final String municipalityId, final String namespace, final String partyId, final Integer actualisationId, final MultipartFile file, final ArchiveActualisationRequest request) {
		final var meta = ofNullable(request).orElseGet(ArchiveActualisationRequest::create);
		final var owned = actualisationsFor(municipalityId, meta.getErrandId(), partyId, null, null).stream()
			.anyMatch(actualisation -> actualisationId.equals(actualisation.getId()));
		// Lifecare's actualisation ids are global and sequential: a foreign one is refused before anything is uploaded.
		if (!owned) {
			throw Problem.valueOf(NOT_FOUND, ACTUALISATION_NOT_FOUND_MESSAGE.formatted(actualisationId));
		}

		final var fileName = ofNullable(file.getOriginalFilename()).filter(StringUtils::hasText).orElse("dokument.pdf");
		final var title = ofNullable(meta.getTitle()).filter(StringUtils::hasText).orElse(fileName);
		final var documentType = ofNullable(meta.getDocumentType()).filter(StringUtils::hasText).orElse(DEFAULT_ARCHIVE_DOCUMENT_TYPE);
		final var documentSenderType = ofNullable(meta.getDocumentSenderType()).filter(StringUtils::hasText).orElse(DEFAULT_ARCHIVE_DOCUMENT_SENDER_TYPE);
		final var senderName = ofNullable(meta.getSenderName()).filter(StringUtils::hasText).orElse(DEFAULT_ARCHIVE_SENDER_NAME);

		actualisationService.uploadAttachment(municipalityId, meta.getErrandId(), partyId, actualisationId,
			new AttachmentUpload(documentType, documentSenderType, title, senderName, fileName, readBytes(file)));

		ofNullable(meta.getErrandId()).filter(StringUtils::hasText)
			.ifPresent(errandId -> addActualisationDecision(municipalityId, namespace, errandId, actualisationId,
				"Actualisation set on errand from archive (id %d).".formatted(actualisationId)));
	}

	private static byte[] readBytes(final MultipartFile file) {
		try {
			return file.getBytes();
		} catch (final IOException e) {
			throw Problem.valueOf(BAD_REQUEST, "Could not read the uploaded file: " + e.getMessage());
		}
	}

	private static Actualisation toActualisation(final ActualisationSummary summary) {
		return Actualisation.create()
			.withId(summary.id())
			.withType(summary.type())
			.withName(summary.name())
			.withDate(summary.date())
			.withReason(summary.reason())
			.withRegards(summary.regards())
			.withFromWho(summary.fromWho())
			.withCaseworker(summary.caseworker())
			.withOrganization(summary.organization())
			.withStatus(summary.status())
			.withInvestigationId(summary.investigationId())
			.withServiceId(summary.serviceId())
			.withDecisionId(summary.decisionId());
	}
}
