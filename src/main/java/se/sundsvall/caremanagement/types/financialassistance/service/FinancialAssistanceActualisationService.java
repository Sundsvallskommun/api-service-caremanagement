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

/**
 * The Lifecare actualisation (case intake) surface — record the actualisation pw-drakel created, list the applicant's
 * actualisations, and archive an uploaded document to a specific actualisation. Recording or archiving is written on
 * the errand (when one is supplied) as a {@code Decision(ACTUALISATION)} so the caseworker sees it in the case's audit
 * trail.
 */
@Service
@Transactional
public class FinancialAssistanceActualisationService {

	private static final String ACTUALISATION_TYPE = "ACTUALISATION";
	private static final String CREATED_BY = "drakel";

	/** How far back the actualisation listing reaches when the caller gives no explicit {@code from} date. */
	private static final int ACTUALISATION_LOOKBACK_MONTHS = 24;
	/**
	 * Lifecare archive defaults — used when the archive request omits the matching field; all overridable per request.
	 *
	 * <p>
	 * Lifecare's {@code InsertDocumentType} / {@code InsertDocumentSenderType} are <strong>catalogue ids</strong>, not
	 * code words: the actualisation proposal's {@code attachmentTypes} carries {@code {id: 1, name: "Inkommen
	 * handling"}} with {@code senderTypes} {@code {id: 1, name: "Den enskilde"}}. The previous values, "ANSOKAN" and
	 * "ENSKILD", were invented here and had never reached the live API — it answers
	 * {@code InsertDocumentType parameter not a number}. Verified against FamilyCare 2026-09-23: 1/1 uploads.
	 *
	 * <p>
	 * Left as constants rather than resolved from the proposal by name because the catalogue holds a single entry and
	 * a lookup would add a proposal fetch to every archive. If it grows, resolve them by name from the proposal.
	 */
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

	/**
	 * Record on the errand the actualisation pw-drakel created in Lifecare. A repeat with the id already recorded writes
	 * nothing, so a retry cannot undo a reassignment the caseworker made after the first call.
	 */
	public void writeBackActualisation(final String municipalityId, final String namespace, final String errandId, final RecordActualisationRequest request) {
		if (!ProcessServiceSender.isPwDrakel()) {
			throw Problem.valueOf(FORBIDDEN, NOT_PW_DRAKEL_MESSAGE);
		}

		final var actualisationId = request.getActualisationId();
		final var recorded = recordedActualisationId(municipalityId, namespace, errandId);
		if (financialAssistanceRepository.findByErrandId(errandId).isEmpty()) {
			throw Problem.valueOf(NOT_FOUND, NOT_FINANCIAL_ASSISTANCE_MESSAGE.formatted(errandId));
		}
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

	/**
	 * The Lifecare actualisation id recorded on the errand — the most recent {@code Decision(ACTUALISATION)} whose value
	 * is an id. Also finds one a caseworker set from the archive route.
	 */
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

	/**
	 * Set the errand's Lifecare actualisation to the given id by recording the canonical {@code Decision(ACTUALISATION)}.
	 */
	private void addActualisationDecision(final String municipalityId, final String namespace, final String errandId, final Integer actualisationId, final String description) {
		decisionService.create(municipalityId, namespace, errandId, Decision.create()
			.withDecisionType(ACTUALISATION_TYPE)
			.withValue(String.valueOf(actualisationId))
			.withDescription(description)
			.withCreatedBy(CREATED_BY));
	}

	/**
	 * List the Lifecare actualisations (case intakes) registered on the applicant, so a caseworker can pick which one a
	 * supplementary application is archived to. The applicant is identified by partyId. The period defaults to the last
	 * {@value #ACTUALISATION_LOOKBACK_MONTHS} months up to today when {@code from}/{@code to} are omitted.
	 */
	@Transactional(readOnly = true)
	public List<Actualisation> listActualisations(final String municipalityId, final String partyId, final LocalDate from, final LocalDate to) {
		return actualisationsFor(municipalityId, null, partyId, from, to);
	}

	/**
	 * The applicant's Lifecare actualisations — a non-proxied worker so an in-class scope check
	 * ({@link #archiveToActualisation}) can reuse it without a self-call to the {@code @Transactional} public method
	 * (which would bypass the Spring proxy — Sonar S6809).
	 */
	private List<Actualisation> actualisationsFor(final String municipalityId, final String errandId, final String partyId, final LocalDate from, final LocalDate to) {
		final var toDate = ofNullable(to).orElseGet(LocalDate::now);
		final var fromDate = ofNullable(from).orElseGet(() -> toDate.minusMonths(ACTUALISATION_LOOKBACK_MONTHS));

		return actualisationService.listActualisations(municipalityId, errandId, partyId, fromDate, toDate).stream()
			.map(FinancialAssistanceActualisationService::toActualisation)
			.toList();
	}

	/**
	 * Archive an uploaded document (e.g. a supplementary application) to a specific Lifecare
	 * actualisation by binding it as an attachment. caremanagement only forwards the bytes — the file is supplied by the
	 * frontend. Document type / sender type / sender name fall back to server defaults when the request omits them; the
	 * title defaults to the uploaded file name. When the request carries an {@code errandId}, the target actualisation id
	 * is recorded on that errand as a {@code Decision(ACTUALISATION)} — setting the errand's Lifecare actualisation to the
	 * one archived to.
	 *
	 * <p>
	 * Gated on ownership: the actualisation id must belong to the given applicant (the same partyId scope as
	 * {@link #listActualisations}), so a caller cannot bind a file to another applicant's actualisation by guessing its
	 * (sequential) Lifecare-global id — a foreign id yields 404 before anything is uploaded.
	 */
	public void archiveToActualisation(final String municipalityId, final String namespace, final String partyId, final Integer actualisationId, final MultipartFile file, final ArchiveActualisationRequest request) {
		final var meta = ofNullable(request).orElseGet(ArchiveActualisationRequest::create);
		final var owned = actualisationsFor(municipalityId, meta.getErrandId(), partyId, null, null).stream()
			.anyMatch(actualisation -> actualisationId.equals(actualisation.getId()));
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

	/** Read the uploaded file's bytes, surfacing an unreadable upload as a 400 rather than an opaque 500. */
	private static byte[] readBytes(final MultipartFile file) {
		try {
			return file.getBytes();
		} catch (final IOException e) {
			throw Problem.valueOf(BAD_REQUEST, "Could not read the uploaded file: " + e.getMessage());
		}
	}

	/** Project the lifecare-module summary onto the API model. */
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
