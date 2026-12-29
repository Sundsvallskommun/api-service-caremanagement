package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.RecordSummary;
import java.time.LocalDate;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.lifecare.service.LifecareCaseHistoryService;
import se.sundsvall.caremanagement.lifecare.service.model.DocumentView;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.CreateLifecareDocumentRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.CreateLifecareJournalNoteRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDocumentType;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareNoteType;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareRecord;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareRecordBody;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareRecordContent;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareRecords;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.UpdateLifecareRecordRequest;
import se.sundsvall.dept44.problem.Problem;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.DOCUMENT;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.JOURNAL_NOTE;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toChangeRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toCreateDocumentRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toCreateJournalNoteRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toCreatedRecord;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toDocumentTypes;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toNoteTypes;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toRecordBodies;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toRecordContent;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toRecords;

/**
 * The applicant's Lifecare journalanteckningar and documents, seen from an errand, read and written live in Lifecare
 * through lifecare-integrator. careM keeps nothing of them but the access-log rows.
 *
 * <p>
 * Lifecare's list is keyed on the person, not the errand. careM sends the applicant's partyId, taken from the errand,
 * and the configured areas; the integrator keeps only the records written under one of them, and answers 404 for a
 * record read or changed by id that is not among them. New records are written on the errand's insats.
 * </p>
 */
@Service
public class LifecareRecordService {

	/** The document kinds Lifecare prints through a print template rather than holding a file for. */
	static final List<String> PRINTED_KINDS = List.of("Regular", "Form");

	static final String NOT_THE_CLIENTS = "The record is not in the applicant's Lifecare record";
	static final String NO_PDF = "Lifecare has no PDF for the document";
	static final String AMBIGUOUS_PDF = "Lifecare has several documents with the same title and date, so the PDF cannot be picked safely";

	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;
	private final LifecareErrandService errandService;
	private final LifecareCaseHistoryService caseHistoryService;
	private final List<String> areas;

	LifecareRecordService(final LifecareIntegratorIntegration lifecareIntegratorIntegration, final LifecareErrandService errandService,
		final LifecareCaseHistoryService caseHistoryService, @Value("${financial-assistance.lifecare.record-areas:EK}") final List<String> areas) {
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
		this.errandService = errandService;
		this.caseHistoryService = caseHistoryService;
		this.areas = areas.stream()
			.map(String::strip)
			.filter(area -> !area.isEmpty())
			.toList();
	}

	/**
	 * The applicant's journalanteckningar and documents under ekonomiskt bistånd, across the applicant's EB akter.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the two groups
	 */
	public LifecareRecords list(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toRecords(lifecareIntegratorIntegration.readRecords(municipalityId, errand.errandId(), errandService.applicantPartyId(errand), areas));
	}

	/**
	 * The bodies of the journalanteckningar, so the list can show each one's text without opening it.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the bodies
	 */
	public List<LifecareRecordBody> journalNoteBodies(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toRecordBodies(lifecareIntegratorIntegration.readJournalNoteContents(municipalityId, errand.errandId(), errandService.applicantPartyId(errand), areas));
	}

	/**
	 * The bodies of the documents that have a written body (not blanketter or PDF files).
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the bodies
	 */
	public List<LifecareRecordBody> documentBodies(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toRecordBodies(lifecareIntegratorIntegration.readDocumentContents(municipalityId, errand.errandId(), errandService.applicantPartyId(errand), areas));
	}

	public LifecareRecordContent readJournalNote(final String municipalityId, final String namespace, final String errandId, final int id) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toRecordContent(lifecareIntegratorIntegration.readJournalNote(municipalityId, errand.errandId(), errandService.applicantPartyId(errand), id, areas), JOURNAL_NOTE);
	}

	public LifecareRecordContent readDocument(final String municipalityId, final String namespace, final String errandId, final int id) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toRecordContent(lifecareIntegratorIntegration.readDocument(municipalityId, errand.errandId(), errandService.applicantPartyId(errand), id, areas), DOCUMENT);
	}

	/**
	 * One of the applicant's documents as a PDF file, for sending it on as a bilaga.
	 *
	 * <p>
	 * The document must be in the applicant's list under Dokument. A written document or a blankett is printed by Lifecare
	 * through lifecare-integrator, with the print template the integrator is configured with, the way Lifecare's own Skriv
	 * ut does; nothing is saved in Lifecare. Lifecare ties print templates to the document's owner and refuses a template
	 * the owner lacks, which answers 502. Any other document is read from Lifecare's FC API, whose documents carry their
	 * own ids, so the FC document is picked by the row's title and date: none yields 404, several 409 rather than a guess.
	 * </p>
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @param  id             the Lifecare record id
	 * @return                the PDF bytes
	 */
	public byte[] readDocumentPdf(final String municipalityId, final String namespace, final String errandId, final int id) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var partyId = errandService.applicantPartyId(errand);
		final var row = lifecareIntegratorIntegration.readRecords(municipalityId, errand.errandId(), partyId, areas).getDocuments().stream()
			.filter(candidate -> candidate != null && Integer.valueOf(id).equals(candidate.getId()))
			.findFirst()
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, NOT_THE_CLIENTS));
		if (isPrinted(row)) {
			return lifecareIntegratorIntegration.printDocument(municipalityId, errand.errandId(), id);
		}
		return storedDocumentPdf(municipalityId, errand, partyId, row);
	}

	public LifecareRecordContent updateJournalNote(final String municipalityId, final String namespace, final String errandId, final int id,
		final UpdateLifecareRecordRequest edit) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toRecordContent(lifecareIntegratorIntegration.changeJournalNote(municipalityId, errand.errandId(), errandService.applicantPartyId(errand), id, areas, toChangeRequest(edit)),
			JOURNAL_NOTE);
	}

	public LifecareRecordContent updateDocument(final String municipalityId, final String namespace, final String errandId, final int id,
		final UpdateLifecareRecordRequest edit) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toRecordContent(lifecareIntegratorIntegration.changeDocument(municipalityId, errand.errandId(), errandService.applicantPartyId(errand), id, areas, toChangeRequest(edit)),
			DOCUMENT);
	}

	/**
	 * The note types a new journalanteckning on the errand's insats can have.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the note types
	 */
	public List<LifecareNoteType> journalNoteTypes(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toNoteTypes(lifecareIntegratorIntegration.readJournalNoteTypes(municipalityId, errand.errandId(), errand.requireServiceId()));
	}

	/**
	 * The document types a new document on the errand's insats can have.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the document types
	 */
	public List<LifecareDocumentType> documentTypes(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toDocumentTypes(lifecareIntegratorIntegration.readDocumentTypes(municipalityId, errand.errandId(), errand.requireServiceId()));
	}

	/**
	 * Writes a new journalanteckning on the errand's insats.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @param  request        the note
	 * @return                the new record's id and category
	 */
	public LifecareRecord createJournalNote(final String municipalityId, final String namespace, final String errandId,
		final CreateLifecareJournalNoteRequest request) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var id = lifecareIntegratorIntegration.createJournalNote(municipalityId, errand.errandId(), errand.requireServiceId(), toCreateJournalNoteRequest(request));
		return toCreatedRecord(id.orElse(null), JOURNAL_NOTE);
	}

	/**
	 * Writes a new document on the errand's insats.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @param  request        the document
	 * @return                the new record's id and category
	 */
	public LifecareRecord createDocument(final String municipalityId, final String namespace, final String errandId,
		final CreateLifecareDocumentRequest request) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var id = lifecareIntegratorIntegration.createDocument(municipalityId, errand.errandId(), errand.requireServiceId(), toCreateDocumentRequest(request));
		return toCreatedRecord(id.orElse(null), DOCUMENT);
	}

	private static boolean isPrinted(final RecordSummary row) {
		return row.getDocumentKind() != null && PRINTED_KINDS.contains(row.getDocumentKind());
	}

	private byte[] storedDocumentPdf(final String municipalityId, final LifecareErrand errand, final String partyId, final RecordSummary row) {
		final var title = row.getTitle();
		final var date = row.getDateTime();
		if (title == null || date == null) {
			throw Problem.valueOf(NOT_FOUND, NO_PDF);
		}
		final var day = LocalDate.parse(date.substring(0, Math.min(date.length(), 10)));
		final var matches = caseHistoryService.listDocuments(municipalityId, errand.errandId(), partyId, day, day).stream()
			.filter(document -> title.equals(document.title()))
			.filter(document -> document.date() != null && document.date().startsWith(day.toString()))
			.map(DocumentView::id)
			.distinct()
			.toList();
		if (matches.isEmpty()) {
			throw Problem.valueOf(NOT_FOUND, NO_PDF);
		}
		if (matches.size() > 1) {
			throw Problem.valueOf(CONFLICT, AMBIGUOUS_PDF);
		}
		return caseHistoryService.documentContent(municipalityId, errand.errandId(), partyId, matches.getFirst());
	}
}
