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

@Service
public class LifecareRecordService {

	/** Document kinds Lifecare prints from a template rather than holding a file for. */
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

	public LifecareRecords list(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toRecords(lifecareIntegratorIntegration.readRecords(municipalityId, errand.errandId(), errandService.applicantPartyId(errand), areas));
	}

	public List<LifecareRecordBody> journalNoteBodies(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toRecordBodies(lifecareIntegratorIntegration.readJournalNoteContents(municipalityId, errand.errandId(), errandService.applicantPartyId(errand), areas));
	}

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

	public List<LifecareNoteType> journalNoteTypes(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toNoteTypes(lifecareIntegratorIntegration.readJournalNoteTypes(municipalityId, errand.errandId(), errand.requireServiceId()));
	}

	public List<LifecareDocumentType> documentTypes(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toDocumentTypes(lifecareIntegratorIntegration.readDocumentTypes(municipalityId, errand.errandId(), errand.requireServiceId()));
	}

	public LifecareRecord createJournalNote(final String municipalityId, final String namespace, final String errandId,
		final CreateLifecareJournalNoteRequest request) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var id = lifecareIntegratorIntegration.createJournalNote(municipalityId, errand.errandId(), errand.requireServiceId(), toCreateJournalNoteRequest(request));
		return toCreatedRecord(id.orElse(null), JOURNAL_NOTE);
	}

	public LifecareRecord createDocument(final String municipalityId, final String namespace, final String errandId,
		final CreateLifecareDocumentRequest request) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var id = lifecareIntegratorIntegration.createDocument(municipalityId, errand.errandId(), errand.requireServiceId(), toCreateDocumentRequest(request));
		return toCreatedRecord(id.orElse(null), DOCUMENT);
	}

	private static boolean isPrinted(final RecordSummary row) {
		return row.getDocumentKind() != null && PRINTED_KINDS.contains(row.getDocumentKind());
	}

	/** The FC API's documents carry ids of their own, so the row's document is matched by title and date. */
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
