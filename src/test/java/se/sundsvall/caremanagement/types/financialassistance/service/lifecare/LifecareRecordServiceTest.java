package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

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
import java.time.Month;
import java.util.List;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.lifecare.service.LifecareCaseHistoryService;
import se.sundsvall.caremanagement.lifecare.service.model.DocumentView;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.CreateLifecareDocumentRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.CreateLifecareJournalNoteRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareRecord;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.UpdateLifecareRecordRequest;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@ExtendWith(MockitoExtension.class)
class LifecareRecordServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String ERRAND_ID = "cb20c51f-fcf3-42c0-b613-de563634a8ec";
	private static final String PARTY_ID = "party-1";
	private static final List<String> AREAS = List.of("EK");
	private static final LifecareErrand ERRAND = new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 2, null, null, null, 2026, 9);

	@Mock
	private LifecareIntegratorIntegration lifecareIntegratorIntegrationMock;
	@Mock
	private LifecareErrandService errandService;
	@Mock
	private LifecareCaseHistoryService caseHistoryService;

	@Captor
	private ArgumentCaptor<CreateJournalNoteRequest> noteCaptor;

	private LifecareRecordService service;

	@BeforeEach
	void setUp() {
		service = new LifecareRecordService(lifecareIntegratorIntegrationMock, errandService, caseHistoryService, List.of(" EK ", ""));
	}

	private void givenErrand() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
	}

	private void givenApplicant() {
		givenErrand();
		when(errandService.applicantPartyId(ERRAND)).thenReturn(PARTY_ID);
	}

	private void givenDocuments(final RecordSummary... documents) {
		givenApplicant();
		when(lifecareIntegratorIntegrationMock.readRecords(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, AREAS)).thenReturn(new RecordsResponse().documents(List.of(documents)));
	}

	@Test
	void listSplitsTheRecordUnderTheConfiguredAreas() {
		givenApplicant();
		when(lifecareIntegratorIntegrationMock.readRecords(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, AREAS)).thenReturn(new RecordsResponse()
			.journalNotes(List.of(new RecordSummary().id(1).title("Anteckning").ownerType("EK Ekonomiskt bistånd").locked(true)))
			.documents(List.of(new RecordSummary().id(3).title("Brev").documentKind("Regular"))));

		final var records = service.list(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(records.getJournalNotes()).singleElement().satisfies(note -> {
			assertThat(note.getId()).isEqualTo("1");
			assertThat(note.getCategory()).isEqualTo("JOURNAL_NOTE");
			assertThat(note.getOwnerTypeText()).isEqualTo("EK Ekonomiskt bistånd");
			assertThat(note.getLocked()).isTrue();
		});
		assertThat(records.getDocuments()).extracting(LifecareRecord::getId, LifecareRecord::getCategory).containsExactly(tuple("3", "DOCUMENT"));
	}

	@Test
	void theBodiesAreReadUnderTheConfiguredAreas() {
		givenApplicant();
		when(lifecareIntegratorIntegrationMock.readJournalNoteContents(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, AREAS)).thenReturn(List.of(new RecordBody().id(1).content("<p>a</p>")));
		when(lifecareIntegratorIntegrationMock.readDocumentContents(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, AREAS)).thenReturn(List.of(new RecordBody().id(3)));

		assertThat(service.journalNoteBodies(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).singleElement().satisfies(body -> {
			assertThat(body.getId()).isEqualTo("1");
			assertThat(body.getContent()).isEqualTo("<p>a</p>");
		});
		assertThat(service.documentBodies(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).singleElement().satisfies(body -> assertThat(body.getContent()).isNull());
	}

	@Test
	void theRecordsAreReadByIdUnderTheConfiguredAreas() {
		givenApplicant();
		when(lifecareIntegratorIntegrationMock.readJournalNote(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, 1, AREAS))
			.thenReturn(new RecordContent().id(1).title("Anteckning").content("<p>a</p>").occurenceDate("2026-09-23").time("10:00").editable(true));
		when(lifecareIntegratorIntegrationMock.readDocument(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, 3, AREAS)).thenReturn(new RecordContent().id(3));

		assertThat(service.readJournalNote(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 1)).satisfies(note -> {
			assertThat(note.getCategory()).isEqualTo("JOURNAL_NOTE");
			assertThat(note.getOccurenceDate()).isEqualTo("2026-09-23");
			assertThat(note.getTime()).isEqualTo("10:00");
			assertThat(note.getEditable()).isTrue();
		});
		assertThat(service.readDocument(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 3)).satisfies(document -> {
			assertThat(document.getCategory()).isEqualTo("DOCUMENT");
			assertThat(document.getEditable()).isFalse();
		});
	}

	@Test
	void aRecordOutsideTheAreasIsTheIntegratorsNotFound() {
		givenApplicant();
		when(lifecareIntegratorIntegrationMock.readJournalNote(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, 6, AREAS)).thenThrow(Problem.valueOf(NOT_FOUND, "No journal note 6"));

		assertRefused(() -> service.readJournalNote(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 6), NOT_FOUND, "No journal note 6");
	}

	@Test
	void theRecordsAreChangedWithTheEdit() {
		givenApplicant();
		final var edit = UpdateLifecareRecordRequest.create().withContent("<p>new</p>").withOccurenceDate("2026-09-24").withTime("11:00").withWriteProtected(true);
		final var change = new ChangeRecordRequest().content("<p>new</p>").occurenceDate(LocalDate.of(2026, Month.SEPTEMBER, 24)).time("11:00")._protected(true);
		when(lifecareIntegratorIntegrationMock.changeJournalNote(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, 1, AREAS, change)).thenReturn(new RecordContent().id(1).content("<p>new</p>"));
		when(lifecareIntegratorIntegrationMock.changeDocument(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, 3, AREAS, change)).thenReturn(new RecordContent().id(3));

		assertThat(service.updateJournalNote(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 1, edit).getContent()).isEqualTo("<p>new</p>");
		assertThat(service.updateDocument(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 3, edit).getId()).isEqualTo("3");
	}

	@Test
	void theTypesAreReadOnTheInsats() {
		givenErrand();
		when(lifecareIntegratorIntegrationMock.readJournalNoteTypes(MUNICIPALITY_ID, ERRAND_ID, 2)).thenReturn(List.of(new JournalNoteType().code(3).name("Journalanteckning").protectedByDefault(true)));
		when(lifecareIntegratorIntegrationMock.readDocumentTypes(MUNICIPALITY_ID, ERRAND_ID, 2)).thenReturn(List.of(new DocumentType().code(13).name("Brev").canChangeOccurenceDate(true)));

		assertThat(service.journalNoteTypes(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).singleElement().satisfies(type -> {
			assertThat(type.getCode()).isEqualTo(3);
			assertThat(type.getProtectedByDefault()).isTrue();
		});
		assertThat(service.documentTypes(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).singleElement().satisfies(type -> {
			assertThat(type.getCanChangeOccurenceDate()).isTrue();
			assertThat(type.getProtectedByDefault()).isFalse();
		});
	}

	@Test
	void createJournalNoteWritesOnTheInsatsAndAnswersTheId() {
		givenErrand();
		when(lifecareIntegratorIntegrationMock.createJournalNote(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(2), noteCaptor.capture())).thenReturn(Optional.of(138));

		final var created = service.createJournalNote(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, CreateLifecareJournalNoteRequest.create()
			.withNoteTypeCode(3).withContent("<p>a</p>").withTitle("Rubrik").withOccurenceDate("2026-09-23").withOccurenceTime("10:00").withWriteProtected(false));

		assertThat(created.getId()).isEqualTo("138");
		assertThat(created.getCategory()).isEqualTo("JOURNAL_NOTE");
		assertThat(noteCaptor.getValue()).isEqualTo(new CreateJournalNoteRequest().noteTypeCode(3).content("<p>a</p>").title("Rubrik")
			.occurenceDate(LocalDate.of(2026, Month.SEPTEMBER, 23)).occurenceTime("10:00")._protected(false));
	}

	@Test
	void createDocumentWithoutAnIdFromLifecareAnswersNoId() {
		givenErrand();
		when(lifecareIntegratorIntegrationMock.createDocument(MUNICIPALITY_ID, ERRAND_ID, 2, new CreateDocumentRequest().documentTypeCode(13).content("x")))
			.thenReturn(Optional.empty());

		final var created = service.createDocument(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, CreateLifecareDocumentRequest.create().withDocumentTypeCode(13).withContent("x"));

		assertThat(created.getId()).isNull();
		assertThat(created.getCategory()).isEqualTo("DOCUMENT");
	}

	@Test
	void createJournalNoteWithoutAnInsats() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID))
			.thenReturn(new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, null, null, null, null, null, null));

		assertThatThrownBy(() -> service.createJournalNote(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID,
			CreateLifecareJournalNoteRequest.create().withContent("x").withNoteTypeCode(1)))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(CONFLICT));
		verifyNoInteractions(lifecareIntegratorIntegrationMock);
	}

	@Test
	void readDocumentPdfReadsAFileFromFc() {
		final var pdf = "%PDF-1.7".getBytes();
		givenDocuments(new RecordSummary().id(4).title("Fil").dateTime("2026-09-23T10:00").documentKind("Pdf"));
		givenFcDocuments(fcDocument("fc-1", "Fil", "2026-09-23T00:00:00"), fcDocument("fc-2", "Annat", "2026-09-23T00:00:00"));
		when(caseHistoryService.documentContent(MUNICIPALITY_ID, ERRAND_ID, "fc-1")).thenReturn(pdf);

		assertThat(service.readDocumentPdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 4)).isEqualTo(pdf);
	}

	@Test
	void readDocumentPdfPrintsAWrittenDocumentAndABlankett() {
		final var pdf = "%PDF-1.7".getBytes();
		givenDocuments(new RecordSummary().id(3).documentKind("Regular"), new RecordSummary().id(5).documentKind("Form"));
		when(lifecareIntegratorIntegrationMock.printDocument(ERRAND_ID, 3)).thenReturn(pdf);
		when(lifecareIntegratorIntegrationMock.printDocument(ERRAND_ID, 5)).thenReturn(pdf);

		assertThat(service.readDocumentPdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 3)).isEqualTo(pdf);
		assertThat(service.readDocumentPdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 5)).isEqualTo(pdf);
		verifyNoInteractions(caseHistoryService);
	}

	@Test
	void readDocumentPdfFailsWhenLifecareRefusesThePrint() {
		givenDocuments(new RecordSummary().id(3).documentKind("Regular"));
		when(lifecareIntegratorIntegrationMock.printDocument(ERRAND_ID, 3)).thenThrow(Problem.valueOf(BAD_GATEWAY, "refused"));

		assertRefused(() -> service.readDocumentPdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 3), BAD_GATEWAY, "refused");
	}

	@Test
	void readDocumentPdfReadsARowWithoutKindFromFc() {
		givenDocuments(new RecordSummary().id(8).title("Fil").dateTime("2026-09-23"));

		assertRefused(() -> service.readDocumentPdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 8), NOT_FOUND, LifecareRecordService.NO_PDF);
		verify(lifecareIntegratorIntegrationMock, never()).printDocument(any(), any(Integer.class));
		verify(caseHistoryService).listDocuments(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(PARTY_ID), eq(LocalDate.of(2026, Month.SEPTEMBER, 23)), eq(LocalDate.of(2026, Month.SEPTEMBER, 23)));
	}

	@Test
	void readDocumentPdfRefusesADocumentNotInTheList() {
		givenDocuments(new RecordSummary().id(3).documentKind("Regular"));

		assertRefused(() -> service.readDocumentPdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 1), NOT_FOUND, LifecareRecordService.NOT_THE_CLIENTS);
		verifyNoInteractions(caseHistoryService);
	}

	@Test
	void readDocumentPdfWhenLifecareHasNoMatchingDocument() {
		givenDocuments(new RecordSummary().id(4).title("Fil").dateTime("2026-09-23T10:00").documentKind("Pdf"));
		givenFcDocuments(fcDocument("fc-1", "Fil", "2026-09-22T00:00:00"));

		assertRefused(() -> service.readDocumentPdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 4), NOT_FOUND, LifecareRecordService.NO_PDF);
		verify(caseHistoryService, never()).documentContent(anyString(), any(), anyString());
	}

	@Test
	void readDocumentPdfRefusesToGuessBetweenTwins() {
		givenDocuments(new RecordSummary().id(4).title("Fil").dateTime("2026-09-23T10:00").documentKind("Pdf"));
		givenFcDocuments(fcDocument("fc-1", "Fil", "2026-09-23T00:00:00"), fcDocument("fc-2", "Fil", "2026-09-23T08:00:00"));

		assertRefused(() -> service.readDocumentPdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 4), CONFLICT, LifecareRecordService.AMBIGUOUS_PDF);
		verify(caseHistoryService, never()).documentContent(anyString(), any(), anyString());
	}

	@Test
	void readDocumentPdfOnARowWithoutDate() {
		givenDocuments(new RecordSummary().id(7).title("Fil").documentKind("Pdf"));

		assertRefused(() -> service.readDocumentPdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 7), NOT_FOUND, LifecareRecordService.NO_PDF);
		verifyNoInteractions(caseHistoryService);
	}

	private void givenFcDocuments(final DocumentView... documents) {
		final var day = LocalDate.of(2026, Month.SEPTEMBER, 23);
		when(caseHistoryService.listDocuments(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, day, day)).thenReturn(List.of(documents));
	}

	private static DocumentView fcDocument(final String id, final String title, final String date) {
		return new DocumentView(id, title, date, "Inkommande handling", "owner", "person");
	}

	private static void assertRefused(final ThrowingCallable call, final HttpStatus status, final String detail) {
		assertThatThrownBy(call).isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
			assertThat(problem.getStatus()).isEqualTo(status);
			assertThat(problem.getDetail()).isEqualTo(detail);
		});
	}
}
