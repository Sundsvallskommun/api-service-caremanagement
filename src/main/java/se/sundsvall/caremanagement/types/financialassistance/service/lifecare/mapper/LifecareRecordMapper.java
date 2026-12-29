package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper;

import generated.se.sundsvall.lifecareintegrator.ChangeRecordRequest;
import generated.se.sundsvall.lifecareintegrator.CreateDocumentRequest;
import generated.se.sundsvall.lifecareintegrator.CreateJournalNoteRequest;
import generated.se.sundsvall.lifecareintegrator.DocumentType;
import generated.se.sundsvall.lifecareintegrator.JournalNoteType;
import generated.se.sundsvall.lifecareintegrator.RecordBody;
import generated.se.sundsvall.lifecareintegrator.RecordContent;
import generated.se.sundsvall.lifecareintegrator.RecordSummary;
import generated.se.sundsvall.lifecareintegrator.RecordsResponse;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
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

import static org.springframework.http.HttpStatus.BAD_REQUEST;

/**
 * Maps lifecare-integrator's journalanteckningar and documents onto careM's API models, and careM's new and changed
 * records onto the integrator's requests.
 */
public final class LifecareRecordMapper {

	public static final String JOURNAL_NOTE = "JOURNAL_NOTE";
	public static final String DOCUMENT = "DOCUMENT";

	private LifecareRecordMapper() {}

	public static LifecareRecords toRecords(final RecordsResponse records) {
		return LifecareRecords.create()
			.withJournalNotes(toRecordList(records.getJournalNotes(), JOURNAL_NOTE))
			.withDocuments(toRecordList(records.getDocuments(), DOCUMENT));
	}

	public static LifecareRecord toRecord(final RecordSummary record, final String category) {
		return LifecareRecord.create()
			.withId(idText(record.getId()))
			.withCategory(category)
			.withTitle(record.getTitle())
			.withDateTime(record.getDateTime())
			.withType(record.getType())
			.withOwnerTypeText(record.getOwnerType())
			.withResponsibleCaseworker(record.getResponsibleCaseworker())
			.withModifiedBy(record.getModifiedBy())
			.withLocked(Boolean.TRUE.equals(record.getLocked()))
			.withWriteProtected(Boolean.TRUE.equals(record.getWriteProtected()))
			.withDocumentKind(record.getDocumentKind());
	}

	/** A record just written, of which Lifecare gives only the id, if that. */
	public static LifecareRecord toCreatedRecord(final Integer id, final String category) {
		return LifecareRecord.create()
			.withId(idText(id))
			.withCategory(category);
	}

	public static List<LifecareRecordBody> toRecordBodies(final List<RecordBody> bodies) {
		return bodies.stream()
			.filter(Objects::nonNull)
			.map(body -> LifecareRecordBody.create().withId(idText(body.getId())).withContent(body.getContent()))
			.toList();
	}

	public static LifecareRecordContent toRecordContent(final RecordContent content, final String category) {
		return LifecareRecordContent.create()
			.withId(idText(content.getId()))
			.withCategory(category)
			.withTitle(content.getTitle())
			.withContent(content.getContent())
			.withOccurenceDate(content.getOccurenceDate())
			.withTime(content.getTime())
			.withEditable(Boolean.TRUE.equals(content.getEditable()));
	}

	public static List<LifecareNoteType> toNoteTypes(final List<JournalNoteType> noteTypes) {
		return noteTypes.stream()
			.filter(Objects::nonNull)
			.map(noteType -> LifecareNoteType.create()
				.withCode(noteType.getCode())
				.withName(noteType.getName())
				.withProtectedByDefault(Boolean.TRUE.equals(noteType.getProtectedByDefault())))
			.toList();
	}

	public static List<LifecareDocumentType> toDocumentTypes(final List<DocumentType> documentTypes) {
		return documentTypes.stream()
			.filter(Objects::nonNull)
			.map(documentType -> LifecareDocumentType.create()
				.withCode(documentType.getCode())
				.withName(documentType.getName())
				.withCanChangeOccurenceDate(Boolean.TRUE.equals(documentType.getCanChangeOccurenceDate()))
				.withProtectedByDefault(Boolean.TRUE.equals(documentType.getProtectedByDefault())))
			.toList();
	}

	public static CreateJournalNoteRequest toCreateJournalNoteRequest(final CreateLifecareJournalNoteRequest request) {
		return new CreateJournalNoteRequest()
			.noteTypeCode(request.getNoteTypeCode())
			.content(request.getContent())
			.title(request.getTitle())
			.occurenceDate(toDate(request.getOccurenceDate()))
			.occurenceTime(request.getOccurenceTime())
			._protected(request.getWriteProtected());
	}

	public static CreateDocumentRequest toCreateDocumentRequest(final CreateLifecareDocumentRequest request) {
		return new CreateDocumentRequest()
			.documentTypeCode(request.getDocumentTypeCode())
			.content(request.getContent())
			.title(request.getTitle())
			.occurenceDate(toDate(request.getOccurenceDate()))
			._protected(request.getWriteProtected());
	}

	public static ChangeRecordRequest toChangeRequest(final UpdateLifecareRecordRequest edit) {
		return new ChangeRecordRequest()
			.content(edit.getContent())
			.occurenceDate(toDate(edit.getOccurenceDate()))
			.time(edit.getTime())
			._protected(edit.getWriteProtected());
	}

	private static List<LifecareRecord> toRecordList(final List<RecordSummary> records, final String category) {
		return records.stream()
			.filter(Objects::nonNull)
			.map(record -> toRecord(record, category))
			.toList();
	}

	private static String idText(final Integer id) {
		return Optional.ofNullable(id).map(String::valueOf).orElse(null);
	}

	private static LocalDate toDate(final String date) {
		if (date == null || date.isBlank()) {
			return null;
		}
		try {
			return LocalDate.parse(date);
		} catch (final DateTimeParseException _) {
			throw Problem.valueOf(BAD_REQUEST, "Not a date: " + date);
		}
	}
}
