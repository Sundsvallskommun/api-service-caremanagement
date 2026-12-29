package se.sundsvall.caremanagement.types.financialassistance.archive;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.attachments.service.AttachmentService;
import se.sundsvall.caremanagement.conversation.spi.ConversationAttachmentView;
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
import se.sundsvall.caremanagement.types.financialassistance.service.HouseholdPartyService.Household;

import static java.util.Collections.emptyList;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MessageArchiveServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String CLOSED = "CLOSED";
	private static final String ERRAND_ID = "11111111-1111-1111-1111-111111111111";
	private static final String ERRAND_NUMBER = "EB-26060001";
	private static final String LABEL = "Meddelanden och bilagor från Draken";
	private static final byte[] MERGED = "merged-pdf".getBytes();
	private static final String PARTY_ID = "aaaaaaaa-0000-4000-8000-000000000001";

	private static final String EXPECTED_FILE_NAME = LABEL + "_" + ERRAND_NUMBER + "_2026-05-12--2026-05-13.pdf";
	private static final String EXPECTED_TITLE = LABEL + "_" + ERRAND_NUMBER + "_2026-05-12--2026-05-13";

	private static final MessageArchiveProperties PROPERTIES = new MessageArchiveProperties(
		MUNICIPALITY_ID, NAMESPACE, 30, "1", "1", LABEL, "Sundsvalls kommun");

	@Mock
	private ErrandService errandServiceMock;
	@Mock
	private ConversationThreadQueryService conversationThreadQueryServiceMock;
	@Mock
	private DecisionService decisionServiceMock;
	@Mock
	private AttachmentService attachmentServiceMock;
	@Mock
	private ActualisationService actualisationServiceMock;
	@Mock
	private HouseholdPartyService householdPartyServiceMock;

	private MessageArchiveService service;

	@BeforeEach
	void setUp() {
		service = new MessageArchiveService(errandServiceMock, conversationThreadQueryServiceMock, decisionServiceMock,
			attachmentServiceMock, actualisationServiceMock, householdPartyServiceMock, PROPERTIES);
		lenient().when(householdPartyServiceMock.household(any(), any(), any()))
			.thenReturn(new Household(Optional.of(PARTY_ID), false, Optional.empty(), Optional.empty()));
	}

	private static Errand errand() {
		return Errand.create().withId(ERRAND_ID).withErrandNumber(ERRAND_NUMBER).withMunicipalityId(MUNICIPALITY_ID).withNamespace(NAMESPACE);
	}

	private static List<ConversationMessageView> thread() {
		return List.of(
			new ConversationMessageView("INBOUND", "Hej, jag bifogar mitt intyg.", "joe01doe", OffsetDateTime.parse("2026-05-12T09:00:00+02:00"),
				List.of(new ConversationAttachmentView("intyg.pdf", "application/pdf", "x".getBytes()))),
			new ConversationMessageView("OUTBOUND", "Tack, mottaget.", "agent", OffsetDateTime.parse("2026-05-13T18:00:00+02:00"), emptyList()));
	}

	private static Decision actualisationDecision(final String value) {
		return Decision.create().withDecisionType("ACTUALISATION").withValue(value);
	}

	@Test
	void archivesEligibleErrand() {
		when(errandServiceMock.findByStatusTouchedBefore(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(CLOSED), any())).thenReturn(List.of(errand()));
		when(attachmentServiceMock.messageHistoryExists(ERRAND_ID)).thenReturn(false);
		when(conversationThreadQueryServiceMock.threadForErrand(ERRAND_ID)).thenReturn(thread());
		when(decisionServiceMock.readAll(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(List.of(actualisationDecision("5012")));
		when(attachmentServiceMock.combineToPdf(any())).thenReturn(MERGED);

		service.archiveClosedErrands();

		// messages page + 1 separator + 1 attachment = 3 combine sources
		verify(attachmentServiceMock).combineToPdf(argThatHasSize(3));
		verify(actualisationServiceMock).uploadAttachment(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, 5012, new AttachmentUpload("1", "1", EXPECTED_TITLE, "Sundsvalls kommun", EXPECTED_FILE_NAME, MERGED));
		verify(attachmentServiceMock).createMessageHistoryAttachment(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, EXPECTED_FILE_NAME, MERGED);
	}

	@Test
	void skipsAnErrandWithoutAnApplicant() {
		when(errandServiceMock.findByStatusTouchedBefore(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(CLOSED), any())).thenReturn(List.of(errand()));
		when(attachmentServiceMock.messageHistoryExists(ERRAND_ID)).thenReturn(false);
		when(conversationThreadQueryServiceMock.threadForErrand(ERRAND_ID)).thenReturn(thread());
		when(decisionServiceMock.readAll(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(List.of(actualisationDecision("5012")));
		when(householdPartyServiceMock.household(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(new Household(Optional.empty(), false, Optional.empty(), Optional.empty()));

		service.archiveClosedErrands();

		verify(attachmentServiceMock, never()).createMessageHistoryAttachment(any(), any(), any(), any(), any());
		verifyNoInteractions(actualisationServiceMock);
	}

	@Test
	void skipsAlreadyArchivedErrand() {
		when(errandServiceMock.findByStatusTouchedBefore(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(CLOSED), any())).thenReturn(List.of(errand()));
		when(attachmentServiceMock.messageHistoryExists(ERRAND_ID)).thenReturn(true);

		service.archiveClosedErrands();

		verifyNoInteractions(conversationThreadQueryServiceMock, decisionServiceMock, actualisationServiceMock);
		verify(attachmentServiceMock, never()).combineToPdf(any());
		verify(attachmentServiceMock, never()).createMessageHistoryAttachment(any(), any(), any(), any(), any());
	}

	@Test
	void skipsErrandWithoutConversation() {
		when(errandServiceMock.findByStatusTouchedBefore(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(CLOSED), any())).thenReturn(List.of(errand()));
		when(attachmentServiceMock.messageHistoryExists(ERRAND_ID)).thenReturn(false);
		when(conversationThreadQueryServiceMock.threadForErrand(ERRAND_ID)).thenReturn(emptyList());

		service.archiveClosedErrands();

		verifyNoInteractions(decisionServiceMock, actualisationServiceMock);
		verify(attachmentServiceMock, never()).combineToPdf(any());
	}

	@Test
	void skipsErrandWhenOnlyCaseworkerHasMessaged() {
		when(errandServiceMock.findByStatusTouchedBefore(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(CLOSED), any())).thenReturn(List.of(errand()));
		when(attachmentServiceMock.messageHistoryExists(ERRAND_ID)).thenReturn(false);
		when(conversationThreadQueryServiceMock.threadForErrand(ERRAND_ID)).thenReturn(List.of(
			new ConversationMessageView("OUTBOUND", "Vänligen komplettera.", "agent", OffsetDateTime.parse("2026-05-12T09:00:00+02:00"), emptyList())));

		service.archiveClosedErrands();

		verifyNoInteractions(decisionServiceMock, actualisationServiceMock);
		verify(attachmentServiceMock, never()).combineToPdf(any());
		verify(attachmentServiceMock, never()).createMessageHistoryAttachment(any(), any(), any(), any(), any());
	}

	@Test
	void skipsErrandWithoutActualisationId() {
		when(errandServiceMock.findByStatusTouchedBefore(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(CLOSED), any())).thenReturn(List.of(errand()));
		when(attachmentServiceMock.messageHistoryExists(ERRAND_ID)).thenReturn(false);
		when(conversationThreadQueryServiceMock.threadForErrand(ERRAND_ID)).thenReturn(thread());
		when(decisionServiceMock.readAll(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(List.of(
			Decision.create().withDecisionType("PAYMENT").withValue("999"),
			actualisationDecision("not-a-number")));

		service.archiveClosedErrands();

		verifyNoInteractions(actualisationServiceMock);
		verify(attachmentServiceMock, never()).combineToPdf(any());
	}

	@Test
	void continuesAfterFailureOnOneErrand() {
		final var failing = Errand.create().withId("22222222-2222-2222-2222-222222222222").withErrandNumber("EB-26060002")
			.withMunicipalityId(MUNICIPALITY_ID).withNamespace(NAMESPACE);

		when(errandServiceMock.findByStatusTouchedBefore(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(CLOSED), any())).thenReturn(List.of(failing, errand()));
		when(attachmentServiceMock.messageHistoryExists(any())).thenReturn(false);
		when(conversationThreadQueryServiceMock.threadForErrand(any())).thenReturn(thread());
		when(decisionServiceMock.readAll(eq(MUNICIPALITY_ID), eq(NAMESPACE), any())).thenReturn(List.of(actualisationDecision("5012")));
		when(attachmentServiceMock.combineToPdf(any())).thenReturn(MERGED);
		final var failingFileName = LABEL + "_EB-26060002_2026-05-12--2026-05-13.pdf";
		doThrow(new RuntimeException("Lifecare down")).when(actualisationServiceMock)
			.uploadAttachment(eq(MUNICIPALITY_ID), eq("22222222-2222-2222-2222-222222222222"), any(), any(), argThat(attachment -> failingFileName.equals(attachment.fileName())));

		service.archiveClosedErrands();

		// The second (healthy) errand is still archived despite the first throwing.
		verify(attachmentServiceMock).createMessageHistoryAttachment(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, EXPECTED_FILE_NAME, MERGED);
		verify(actualisationServiceMock).uploadAttachment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), any(), any(), any());
	}

	private static List<SourceFile> argThatHasSize(final int size) {
		return argThat(list -> list != null && list.size() == size);
	}
}
