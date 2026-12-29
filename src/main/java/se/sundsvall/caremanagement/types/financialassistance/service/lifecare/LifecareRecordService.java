package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
import se.sundsvall.caremanagement.types.financialassistance.service.LifecareRecordFilter;
import se.sundsvall.dept44.problem.Problem;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareNodeValues.integer;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareNodeValues.text;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareNodeValues.textOrEmpty;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.DOCUMENT;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.JOURNAL_NOTE;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.activeNoteTypes;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.applyRecordEdit;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.findRecord;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.isEditable;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.textRecordIds;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toDocumentBody;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toDocumentTypes;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toJournalNoteBody;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toNoteTypes;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toRecord;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toRecordContent;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.toRecords;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareRecordMapper.writableDocumentTypes;

/**
 * The applicant's Lifecare journalanteckningar and documents, seen from an errand, read and written live in Lifecare.
 * careM keeps nothing of them but the access-log rows.
 *
 * <p>
 * Lifecare's list is keyed on the person, not the errand: it spans every akt the applicant has, other units' included.
 * Only the rows written under an ekonomiskt bistånd owner are kept ({@link LifecareRecordFilter}), and every list,
 * body,
 * read, change and PDF below works on that filtered list. The applicant's partyId comes from the errand, never from the
 * caller. A record read or changed by id must be in the filtered list, so an errand can reach neither another person's
 * record nor another unit's by naming its id. New records are written on the errand's insats.
 * </p>
 */
@Service
public class LifecareRecordService {

	static final String PATH_NOTE_PROPOSAL = "services/{serviceId}/journal-notes/proposal";
	static final String PATH_DOCUMENT_PROPOSAL = "services/{serviceId}/documents/proposal";
	static final String PATH_READ_NOTE_FOR_EDIT = "journal-notes/{id}/edit";
	static final String PATH_READ_DOCUMENT_FOR_EDIT = "documents/{id}/edit";

	/** The document kinds Lifecare prints through a print template rather than holding a file for. */
	static final List<String> PRINTED_KINDS = List.of("Regular", "Form");

	static final String NOT_THE_CLIENTS = "The record is not in the applicant's Lifecare record";
	static final String FINALISED = "The record is finalised in Lifecare and can no longer be edited";
	static final String UNKNOWN_NOTE_TYPE = "Anteckningstypen finns inte i Lifecare";
	static final String UNKNOWN_DOCUMENT_TYPE = "Dokumenttypen finns inte i Lifecare";
	static final String UNEXPECTED_ANSWER = "Lifecare answered %s without the expected object";
	static final String NO_PDF = "Lifecare has no PDF for the document";
	static final String AMBIGUOUS_PDF = "Lifecare has several documents with the same title and date, so the PDF cannot be picked safely";

	private static final Logger LOG = LoggerFactory.getLogger(LifecareRecordService.class);

	/** The category and the resource read for edit of one kind of record. */
	private record Kind(String category, String editPath) {
	}

	private static final Kind NOTE = new Kind(JOURNAL_NOTE, PATH_READ_NOTE_FOR_EDIT);
	private static final Kind DOC = new Kind(DOCUMENT, PATH_READ_DOCUMENT_FOR_EDIT);

	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;
	private final LifecareErrandService errandService;
	private final LifecareCaseHistoryService caseHistoryService;
	private final LifecareRecordFilter recordFilter;

	LifecareRecordService(final LifecareIntegratorIntegration lifecareIntegratorIntegration, final LifecareErrandService errandService,
		final LifecareCaseHistoryService caseHistoryService, final LifecareRecordFilter recordFilter) {
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
		this.errandService = errandService;
		this.caseHistoryService = caseHistoryService;
		this.recordFilter = recordFilter;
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
		return toRecords(readList(errand));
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
		return bodies(municipalityId, namespace, errandId, NOTE);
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
		return bodies(municipalityId, namespace, errandId, DOC);
	}

	public LifecareRecordContent readJournalNote(final String municipalityId, final String namespace, final String errandId, final int id) {
		return read(municipalityId, namespace, errandId, id, NOTE);
	}

	public LifecareRecordContent readDocument(final String municipalityId, final String namespace, final String errandId, final int id) {
		return read(municipalityId, namespace, errandId, id, DOC);
	}

	/**
	 * One of the applicant's documents as a PDF file, for sending it on as a bilaga.
	 *
	 * <p>
	 * The document must be in the applicant's ProfessionalWeb list under Dokument. A written document or a blankett is
	 * printed by Lifecare through lifecare-integrator, with the print template the integrator is configured with, the way
	 * Lifecare's own Skriv ut does; nothing is saved in
	 * Lifecare. Lifecare ties print templates to the document's owner and refuses a template the owner lacks, which answers
	 * 502. Any other document is read from Lifecare's FC API, whose documents carry their own ids, so the FC document is
	 * picked by the row's title and date: none yields 404, several 409 rather than a guess.
	 * </p>
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @param  id             the ProfessionalWeb record id
	 * @return                the PDF bytes
	 */
	public byte[] readDocumentPdf(final String municipalityId, final String namespace, final String errandId, final int id) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var row = findRecord(readList(errand), id, DOCUMENT)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, NOT_THE_CLIENTS));
		final byte[] pdf;
		if (PRINTED_KINDS.contains(textOrEmpty(row.path("documentType_Name")))) {
			pdf = lifecareIntegratorIntegration.printDocument(errand.errandId(), id);
		} else {
			pdf = storedDocumentPdf(municipalityId, errand, row);
		}
		return pdf;
	}

	public LifecareRecordContent updateJournalNote(final String municipalityId, final String namespace, final String errandId, final int id,
		final UpdateLifecareRecordRequest edit) {
		return update(municipalityId, namespace, errandId, id, edit, NOTE);
	}

	public LifecareRecordContent updateDocument(final String municipalityId, final String namespace, final String errandId, final int id,
		final UpdateLifecareRecordRequest edit) {
		return update(municipalityId, namespace, errandId, id, edit, DOC);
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
		return toNoteTypes(lifecareIntegratorIntegration.readJournalNoteProposal(errand.errandId(), errand.requireServiceId()));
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
		return toDocumentTypes(lifecareIntegratorIntegration.readDocumentProposal(errand.errandId(), errand.requireServiceId()));
	}

	/**
	 * Writes a new journalanteckning on the errand's insats, the way Lifecare's own editor does: the proposal's blank note,
	 * filled in.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @param  request        the note
	 * @return                the new row, as Lifecare answers it
	 */
	public LifecareRecord createJournalNote(final String municipalityId, final String namespace, final String errandId,
		final CreateLifecareJournalNoteRequest request) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var proposal = lifecareIntegratorIntegration.readJournalNoteProposal(errand.errandId(), errand.requireServiceId());
		final var noteType = activeNoteTypes(proposal).stream()
			.filter(candidate -> request.getNoteTypeCode().equals(integer(candidate.path("id"))))
			.findFirst()
			.orElseThrow(() -> Problem.valueOf(BAD_REQUEST, UNKNOWN_NOTE_TYPE));

		final var created = lifecareIntegratorIntegration.createJournalNote(errand.errandId(),
			toJournalNoteBody(requireObject(proposal.path("documentJournalNote"), PATH_NOTE_PROPOSAL), noteType, request));
		return toRecord(created, JOURNAL_NOTE);
	}

	/**
	 * Writes a new document on the errand's insats, the way Lifecare's own editor does: the proposal's blank document,
	 * filled in.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @param  request        the document
	 * @return                the new row, as Lifecare answers it
	 */
	public LifecareRecord createDocument(final String municipalityId, final String namespace, final String errandId,
		final CreateLifecareDocumentRequest request) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var proposal = lifecareIntegratorIntegration.readDocumentProposal(errand.errandId(), errand.requireServiceId());
		final var documentType = writableDocumentTypes(proposal).stream()
			.filter(candidate -> request.getDocumentTypeCode().equals(integer(candidate.path("documentCode"))))
			.findFirst()
			.orElseThrow(() -> Problem.valueOf(BAD_REQUEST, UNKNOWN_DOCUMENT_TYPE));

		final var created = lifecareIntegratorIntegration.createDocument(errand.errandId(),
			toDocumentBody(requireObject(proposal.path("document"), PATH_DOCUMENT_PROPOSAL), documentType, request));
		return toRecord(created, DOCUMENT);
	}

	/**
	 * Each body is read on its own, in view mode (a bulk read must not look like the records were opened for editing). A
	 * body Lifecare will not hand over is left out rather than failing the rest.
	 */
	private List<LifecareRecordBody> bodies(final String municipalityId, final String namespace, final String errandId, final Kind kind) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return textRecordIds(readList(errand), kind.category()).stream()
			.map(id -> readBody(errand.errandId(), kind, id))
			.toList();
	}

	private LifecareRecordBody readBody(final String errandId, final Kind kind, final String id) {
		try {
			final var body = readInViewMode(errandId, kind, Integer.parseInt(id));
			final var content = text(body.path("content"));
			if (content == null) {
				return LifecareRecordBody.create().withId(id).withContent("");
			}
			return LifecareRecordBody.create().withId(id).withContent(content);
		} catch (final RuntimeException e) {
			LOG.info("Left out the body of Lifecare record {} ({})", id, e.getClass().getSimpleName());
			return LifecareRecordBody.create().withId(id);
		}
	}

	private LifecareRecordContent read(final String municipalityId, final String namespace, final String errandId, final int id, final Kind kind) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		assertTheClients(errand, id, kind);
		return toRecordContent(readEditable(errand.errandId(), kind, id), kind.category());
	}

	/**
	 * Reads the record, applies the edit onto its own object and posts it back. Editability is checked against the freshly
	 * read record rather than trusted from the caller, so a record finalised in Lifecare since it was opened is refused
	 * rather than overwritten.
	 */
	private LifecareRecordContent update(final String municipalityId, final String namespace, final String errandId, final int id,
		final UpdateLifecareRecordRequest edit, final Kind kind) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		assertTheClients(errand, id, kind);
		final var editable = readEditable(errand.errandId(), kind, id);
		if (!isEditable(editable)) {
			throw Problem.valueOf(CONFLICT, FINALISED);
		}
		final var updated = applyRecordEdit(editable, edit);
		save(errand.errandId(), kind, id, updated);
		return toRecordContent(updated, kind.category());
	}

	/**
	 * The record in the shape Lifecare's own editor works on, the object that goes back on save.
	 */
	private ObjectNode readEditable(final String errandId, final Kind kind, final int id) {
		if (kind == NOTE) {
			return requireObject(lifecareIntegratorIntegration.readJournalNoteForEdit(errandId, id), kind.editPath());
		}
		return requireObject(lifecareIntegratorIntegration.readDocumentForEdit(errandId, id), kind.editPath());
	}

	private JsonNode readInViewMode(final String errandId, final Kind kind, final int id) {
		if (kind == NOTE) {
			return lifecareIntegratorIntegration.readJournalNote(errandId, id);
		}
		return lifecareIntegratorIntegration.readDocument(errandId, id);
	}

	private void save(final String errandId, final Kind kind, final int id, final ObjectNode updated) {
		if (kind == NOTE) {
			lifecareIntegratorIntegration.updateJournalNote(errandId, id, updated);
		} else {
			lifecareIntegratorIntegration.updateDocument(errandId, id, updated);
		}
	}

	/**
	 * The record must be the applicant's and of the kind the route reads — a document id must not pass as a journal note
	 * the kind-specific Lifecare endpoint would then fetch whatever it is.
	 */
	private void assertTheClients(final LifecareErrand errand, final int id, final Kind kind) {
		if (findRecord(readList(errand), id, kind.category()).isEmpty()) {
			throw Problem.valueOf(NOT_FOUND, NOT_THE_CLIENTS);
		}
	}

	private byte[] storedDocumentPdf(final String municipalityId, final LifecareErrand errand, final JsonNode row) {
		final var title = text(row.path("title"));
		final var date = text(row.path("date"));
		if (title == null || date == null) {
			throw Problem.valueOf(NOT_FOUND, NO_PDF);
		}
		final var day = LocalDate.parse(date.substring(0, Math.min(date.length(), 10)));
		final var matches = caseHistoryService.listDocuments(municipalityId, errand.errandId(), errandService.applicantPartyId(errand), day, day).stream()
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
		return caseHistoryService.documentContent(municipalityId, errand.errandId(), matches.getFirst());
	}

	/** The applicant's list, with only the rows written under an ekonomiskt bistånd owner. */
	private JsonNode readList(final LifecareErrand errand) {
		return recordFilter.financialAssistanceOnly(lifecareIntegratorIntegration.listDocuments(errand.errandId(), errandService.applicantPartyId(errand)));
	}

	private static ObjectNode requireObject(final JsonNode node, final String path) {
		if (node instanceof final ObjectNode object) {
			return object;
		}
		throw Problem.valueOf(BAD_GATEWAY, UNEXPECTED_ANSWER.formatted(path));
	}

}
