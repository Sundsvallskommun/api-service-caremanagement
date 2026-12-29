package se.sundsvall.caremanagement.lifecare.integration.integrator;

import feign.Request;
import feign.RetryableException;
import generated.se.sundsvall.lifecareintegrator.Actualisation;
import generated.se.sundsvall.lifecareintegrator.ActualisationProposal;
import generated.se.sundsvall.lifecareintegrator.AddJobStimulusPeriodRequest;
import generated.se.sundsvall.lifecareintegrator.Calculation;
import generated.se.sundsvall.lifecareintegrator.CalculationProposal;
import generated.se.sundsvall.lifecareintegrator.ChangeRecordRequest;
import generated.se.sundsvall.lifecareintegrator.ChangeReminderRequest;
import generated.se.sundsvall.lifecareintegrator.CreateCalculationRequest;
import generated.se.sundsvall.lifecareintegrator.CreateDocumentRequest;
import generated.se.sundsvall.lifecareintegrator.CreateJournalNoteRequest;
import generated.se.sundsvall.lifecareintegrator.CreateReminderRequest;
import generated.se.sundsvall.lifecareintegrator.CreateResponse;
import generated.se.sundsvall.lifecareintegrator.Decision;
import generated.se.sundsvall.lifecareintegrator.DecisionReason;
import generated.se.sundsvall.lifecareintegrator.DecisionReasonsResponse;
import generated.se.sundsvall.lifecareintegrator.DecisionRequest;
import generated.se.sundsvall.lifecareintegrator.DecisionType;
import generated.se.sundsvall.lifecareintegrator.DecisionTypesResponse;
import generated.se.sundsvall.lifecareintegrator.DecisionsResponse;
import generated.se.sundsvall.lifecareintegrator.DocumentMetadata;
import generated.se.sundsvall.lifecareintegrator.DocumentType;
import generated.se.sundsvall.lifecareintegrator.DocumentTypesResponse;
import generated.se.sundsvall.lifecareintegrator.JobStimulusPeriod;
import generated.se.sundsvall.lifecareintegrator.JobStimulusPeriodsResponse;
import generated.se.sundsvall.lifecareintegrator.JournalNoteType;
import generated.se.sundsvall.lifecareintegrator.JournalNoteTypesResponse;
import generated.se.sundsvall.lifecareintegrator.LatestNormCalculation;
import generated.se.sundsvall.lifecareintegrator.LatestNormCalculationsResponse;
import generated.se.sundsvall.lifecareintegrator.NormCalculation;
import generated.se.sundsvall.lifecareintegrator.NormCalculationCatalogue;
import generated.se.sundsvall.lifecareintegrator.NormCalculationCatalogueEntry;
import generated.se.sundsvall.lifecareintegrator.NormCalculationChange;
import generated.se.sundsvall.lifecareintegrator.Organization;
import generated.se.sundsvall.lifecareintegrator.PagedActualisationResponse;
import generated.se.sundsvall.lifecareintegrator.PagedCalculationResponse;
import generated.se.sundsvall.lifecareintegrator.PagedDocumentResponse;
import generated.se.sundsvall.lifecareintegrator.PagedPaymentResponse;
import generated.se.sundsvall.lifecareintegrator.Payment;
import generated.se.sundsvall.lifecareintegrator.PaymentOptions;
import generated.se.sundsvall.lifecareintegrator.Person;
import generated.se.sundsvall.lifecareintegrator.RecordBody;
import generated.se.sundsvall.lifecareintegrator.RecordContent;
import generated.se.sundsvall.lifecareintegrator.RecordContentsResponse;
import generated.se.sundsvall.lifecareintegrator.RecordsResponse;
import generated.se.sundsvall.lifecareintegrator.RegisterPaymentRequest;
import generated.se.sundsvall.lifecareintegrator.RegisteredPayment;
import generated.se.sundsvall.lifecareintegrator.RegisteredPaymentsResponse;
import generated.se.sundsvall.lifecareintegrator.Reminder;
import generated.se.sundsvall.lifecareintegrator.ReminderOptions;
import generated.se.sundsvall.lifecareintegrator.RemindersResponse;
import generated.se.sundsvall.lifecareintegrator.SavedDecision;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.multipart.MultipartFile;
import se.sundsvall.caremanagement.lifecare.service.AttachmentUpload;
import se.sundsvall.dept44.configuration.feign.decoder.ProblemErrorDecoder;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.dept44.support.Identifier;

import static generated.se.sundsvall.lifecareintegrator.Decision.SourceEnum.ELDERLY_CARE;
import static generated.se.sundsvall.lifecareintegrator.Decision.SourceEnum.FAMILY_CARE;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.time.Month.APRIL;
import static java.time.Month.JUNE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;
import static org.springframework.http.MediaType.APPLICATION_PDF_VALUE;
import static se.sundsvall.caremanagement.lifecare.integration.DecodedProblems.decode;
import static se.sundsvall.caremanagement.lifecare.integration.integrator.IntegratorSender.SYSTEM_SENDER;

@ExtendWith(MockitoExtension.class)
class LifecareIntegratorIntegrationTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String OTHER_MUNICIPALITY_ID = "2262";
	private static final String ERRAND_ID = "b82bd8ac-1507-4d9a-958d-369261eecc15";

	private static final String PARTY_ID = "6a5c3d18-1f2b-4e77-9c0a-2b3d4e5f6a7b";
	private static final LocalDate START = LocalDate.of(2026, APRIL, 1);
	private static final LocalDate END = LocalDate.of(2026, JUNE, 30);

	@Mock
	private LifecareIntegratorClient lifecareIntegratorClientMock;

	@InjectMocks
	private LifecareIntegratorIntegration lifecareIntegratorIntegration;

	@Test
	void leavesTheSenderToDept44WhenThereIsACaller() {
		Identifier.set(Identifier.parse("joe01doe; type=adAccount"));
		try {
			when(lifecareIntegratorClientMock.getCalculations(MUNICIPALITY_ID, ERRAND_ID, null, PARTY_ID, START, END)).thenReturn(new PagedCalculationResponse());

			lifecareIntegratorIntegration.getCalculations(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END);

			verify(lifecareIntegratorClientMock).getCalculations(MUNICIPALITY_ID, ERRAND_ID, null, PARTY_ID, START, END);
		} finally {
			Identifier.remove();
		}
	}

	@Test
	void getCalculationsPassesThePartyIdStraightThrough() {
		when(lifecareIntegratorClientMock.getCalculations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END)).thenReturn(new PagedCalculationResponse());

		lifecareIntegratorIntegration.getCalculations(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END);

		verify(lifecareIntegratorClientMock).getCalculations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END);
		verifyNoMoreInteractions(lifecareIntegratorClientMock);
	}

	@Test
	void getCalculationsHandsTheIntegratorsCalculationsBack() {
		final var calculation = new Calculation().id(5012).normSum(BigDecimal.valueOf(12345));
		when(lifecareIntegratorClientMock.getCalculations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END)).thenReturn(new PagedCalculationResponse()
			.calculations(List.of(calculation)));

		assertThat(lifecareIntegratorIntegration.getCalculations(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END)).containsExactly(calculation);
	}

	@Test
	void getCalculationsWithNoResponseYieldsAnEmptyList() {
		when(lifecareIntegratorClientMock.getCalculations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END)).thenReturn(null);

		assertThat(lifecareIntegratorIntegration.getCalculations(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END)).isEmpty();
	}

	/**
	 * The failure message deliberately says only what class of failure it was. A Feign exception embeds the request
	 * line, which on this route carries the party id and the query window.
	 */
	@Test
	void getCalculationsTranslatesAnUpstreamFailureIntoBadGateway() {
		when(lifecareIntegratorClientMock.getCalculations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END)).thenThrow(new IllegalStateException("GET /2281/calculations?partyId=" + PARTY_ID));

		assertThatThrownBy(() -> lifecareIntegratorIntegration.getCalculations(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY)
			.hasMessageContaining("fetching calculations")
			.hasMessageContaining("IllegalStateException")
			.hasMessageNotContaining(PARTY_ID);
	}

	@Test
	void getDecisionsKeepsOnlyTheFamilyCareDecisions() {
		final var familyCare = new Decision().source(FAMILY_CARE).decisionId("4711");
		when(lifecareIntegratorClientMock.getDecisions(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END)).thenReturn(new DecisionsResponse()
			.decisions(List.of(familyCare, new Decision().source(ELDERLY_CARE).decisionId("4712"))));

		assertThat(lifecareIntegratorIntegration.getDecisions(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END)).containsExactly(familyCare);
	}

	@Test
	void getActualisationsPaymentsAndDocumentsHandTheIntegratorsListsBack() {
		final var actualisation = new Actualisation().id(12);
		final var payment = new Payment().id(9);
		final var document = new DocumentMetadata().id("doc-1");
		when(lifecareIntegratorClientMock.getActualisations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END)).thenReturn(new PagedActualisationResponse().actualisations(List.of(actualisation)));
		when(lifecareIntegratorClientMock.getPayments(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END)).thenReturn(new PagedPaymentResponse().payments(List.of(payment)));
		when(lifecareIntegratorClientMock.getDocuments(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END)).thenReturn(new PagedDocumentResponse().documents(List.of(document)));

		assertThat(lifecareIntegratorIntegration.getActualisations(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END)).containsExactly(actualisation);
		assertThat(lifecareIntegratorIntegration.getPayments(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END)).containsExactly(payment);
		assertThat(lifecareIntegratorIntegration.getDocuments(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END)).containsExactly(document);
	}

	@Test
	void theListReadsYieldEmptyListsWithNoResponse() {
		assertThat(lifecareIntegratorIntegration.getDecisions(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END)).isEmpty();
		assertThat(lifecareIntegratorIntegration.getActualisations(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END)).isEmpty();
		assertThat(lifecareIntegratorIntegration.getPayments(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END)).isEmpty();
		assertThat(lifecareIntegratorIntegration.getDocuments(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END)).isEmpty();
	}

	@Test
	void getDocumentContentNamesThePerson() {
		final var content = "%PDF-1.7".getBytes(UTF_8);
		when(lifecareIntegratorClientMock.getDocumentContent(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, "doc-1", PARTY_ID)).thenReturn(content);

		assertThat(lifecareIntegratorIntegration.getDocumentContent(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, "doc-1")).isEqualTo(content);
	}

	@Test
	void getPersonGoesThroughTheIntegrator() {
		final var person = new Person().name("Berit Berg").addressProtection(true);
		when(lifecareIntegratorClientMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID)).thenReturn(person);

		assertThat(lifecareIntegratorIntegration.getPerson(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID)).contains(person);
	}

	private static ThrowableProblem integratorAnswered(final int status, final String body) {
		return decode(new ProblemErrorDecoder("lifecare-integrator", List.of(400, 403, 404, 409, 422, 503)), status, body);
	}

	@Test
	void getPersonIsEmptyWhenLifecareHoldsNoSuchPerson() {
		// A first-time applicant: the integrator answers 404 No person found. That is an answer, not a failure.
		when(lifecareIntegratorClientMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID)).thenThrow(integratorAnswered(404,
			"{\"title\":\"Not Found\",\"status\":404,\"detail\":\"No person found for partyId '" + PARTY_ID + "'\"}"));

		assertThat(lifecareIntegratorIntegration.getPerson(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID)).isEmpty();
	}

	@Test
	void getPersonStillFailsWhenPartyCannotResolveThePartyId() {
		// The integrator's other 404: the identity itself is unknown. Not the same as Lifecare not holding the person.
		when(lifecareIntegratorClientMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID)).thenThrow(integratorAnswered(404,
			"{\"title\":\"Not Found\",\"status\":404,\"detail\":\"No person number found for partyId '" + PARTY_ID + "'\"}"));

		assertThatThrownBy(() -> lifecareIntegratorIntegration.getPerson(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY)
			.hasMessageContaining("fetching the person");
	}

	@Test
	void getPersonStillFailsOnAnUnexplainedNotFound() {
		// A 404 from a wrong route or a proxy carries no explanation of ours — never read as a missing person.
		when(lifecareIntegratorClientMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID)).thenThrow(integratorAnswered(404, null));

		assertThatThrownBy(() -> lifecareIntegratorIntegration.getPerson(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY);
	}

	@Test
	void theProposalsGoThroughTheIntegrator() {
		final var calculationProposal = new CalculationProposal().actualisationMandatory(true);
		final var actualisationProposal = new ActualisationProposal().organizations(List.of(new Organization().name("IFO Ekonomiskt bistånd")));
		when(lifecareIntegratorClientMock.getCalculationProposal(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID)).thenReturn(calculationProposal);
		when(lifecareIntegratorClientMock.getActualisationProposal(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID)).thenReturn(actualisationProposal);

		assertThat(lifecareIntegratorIntegration.getCalculationProposal(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID)).isSameAs(calculationProposal);
		assertThat(lifecareIntegratorIntegration.getActualisationProposal(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID)).isSameAs(actualisationProposal);
	}

	// ---- Writes -----------------------------------------------------------------------------------------------------

	@Test
	void createCalculationSendsTheRequestAndReturnsTheCreatedId() {
		final var request = completeCalculationRequest();
		when(lifecareIntegratorClientMock.createCalculation(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, request)).thenReturn(new CreateResponse().id(5012));

		assertThat(lifecareIntegratorIntegration.createCalculation(MUNICIPALITY_ID, ERRAND_ID, request)).isEqualTo(5012);
	}

	/**
	 * The integrator declares these non-nullable. Naming them beats a constraint violation from two hops away, and it
	 * has to happen before the call so an incomplete request never reaches Lifecare.
	 */
	@Test
	void createCalculationNamesTheRequiredFieldsTheRequestIsMissing() {

		assertThatThrownBy(() -> lifecareIntegratorIntegration.createCalculation(MUNICIPALITY_ID, ERRAND_ID, new CreateCalculationRequest().partyId(PARTY_ID)))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasMessageContaining("normId")
			.hasMessageContaining("calculationDate")
			.hasMessageContaining("calculationFromDate")
			.hasMessageContaining("calculationToDate");

		verify(lifecareIntegratorClientMock, never()).createCalculation(any(), any(), any(), any());
	}

	/** A create that answers without an id yields null rather than an exception; the caller decides what that means. */
	@Test
	void aCreateWithNoIdInTheResponseYieldsNull() {
		when(lifecareIntegratorClientMock.createCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(SYSTEM_SENDER), any())).thenReturn(new CreateResponse());

		assertThat(lifecareIntegratorIntegration.createCalculation(MUNICIPALITY_ID, ERRAND_ID, completeCalculationRequest())).isNull();
	}

	/** The attachment names the person its actualisation is about, and the bytes are sent as a PDF part. */
	@Test
	void postActualisationAttachmentUploadsThePdfForThePerson() {
		final var content = "%PDF-1.7".getBytes(UTF_8);

		lifecareIntegratorIntegration.postActualisationAttachment(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, 88, new AttachmentUpload("Hyresavi", "Den enskilde", "Hyra juni", "Berit Berg", "hyra.pdf", content));

		final var file = ArgumentCaptor.forClass(MultipartFile.class);
		verify(lifecareIntegratorClientMock).addActualisationAttachment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(SYSTEM_SENDER), eq(88), eq(PARTY_ID), eq("Hyresavi"), eq("Den enskilde"),
			eq("Hyra juni"), eq("Berit Berg"), file.capture());
		assertThat(file.getValue().getName()).isEqualTo("file");
		assertThat(file.getValue().getOriginalFilename()).isEqualTo("hyra.pdf");
		assertThat(file.getValue().getContentType()).isEqualTo(APPLICATION_PDF_VALUE);
		assertThatNoException().isThrownBy(() -> assertThat(file.getValue().getBytes()).isEqualTo(content));
	}

	private static CreateCalculationRequest completeCalculationRequest() {
		return new CreateCalculationRequest()
			.partyId(PARTY_ID)
			.normId(7)
			.calculationDate(LocalDate.of(2026, JUNE, 1))
			.calculationFromDate(LocalDate.of(2026, JUNE, 1))
			.calculationToDate(LocalDate.of(2026, JUNE, 30));
	}

	// Reminders

	@Test
	void readRemindersReadsTheInsatsReminders() {
		final var reminders = List.of(new Reminder().id(40));
		when(lifecareIntegratorClientMock.getReminders(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53)).thenReturn(new RemindersResponse().reminders(reminders));

		assertThat(lifecareIntegratorIntegration.readReminders(OTHER_MUNICIPALITY_ID, ERRAND_ID, 53)).isEqualTo(reminders);
	}

	@Test
	void readReminderOptionsReadsTheInsatsOptions() {
		final var options = new ReminderOptions().defaultPriority(2);
		when(lifecareIntegratorClientMock.getReminderOptions(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53)).thenReturn(options);

		assertThat(lifecareIntegratorIntegration.readReminderOptions(OTHER_MUNICIPALITY_ID, ERRAND_ID, 53)).isEqualTo(options);
	}

	@Test
	void createReminderPostsTheRequestOnTheInsats() {
		final var body = new CreateReminderRequest().text("Kontrollera hyran");

		lifecareIntegratorIntegration.createReminder(OTHER_MUNICIPALITY_ID, ERRAND_ID, 53, body);

		verify(lifecareIntegratorClientMock).createReminder(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53, body);
	}

	@Test
	void changeReminderPutsTheRequestOnTheReminder() {
		final var body = new ChangeReminderRequest().text("Klar");

		lifecareIntegratorIntegration.changeReminder(OTHER_MUNICIPALITY_ID, ERRAND_ID, 53, 40, body);

		verify(lifecareIntegratorClientMock).changeReminder(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53, 40, body);
	}

	@Test
	void removeReminderRemovesTheReminder() {
		lifecareIntegratorIntegration.removeReminder(OTHER_MUNICIPALITY_ID, ERRAND_ID, 53, 40);

		verify(lifecareIntegratorClientMock).removeReminder(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53, 40);
	}

	// Job stimulus

	@Test
	void readJobStimulusPeriodsReadsTheInsatsPeriods() {
		final var periods = List.of(new JobStimulusPeriod().id(101));
		when(lifecareIntegratorClientMock.getJobStimulusPeriods(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24)).thenReturn(new JobStimulusPeriodsResponse().periods(periods));

		assertThat(lifecareIntegratorIntegration.readJobStimulusPeriods(OTHER_MUNICIPALITY_ID, ERRAND_ID, 24)).isEqualTo(periods);
	}

	@Test
	void addJobStimulusPeriodPostsTheRequestOnTheInsats() {
		final var body = new AddJobStimulusPeriodRequest().fromDate(LocalDate.of(2028, 1, 15));
		final var periods = List.of(new JobStimulusPeriod().id(110));
		when(lifecareIntegratorClientMock.addJobStimulusPeriod(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24, body)).thenReturn(new JobStimulusPeriodsResponse().periods(periods));

		assertThat(lifecareIntegratorIntegration.addJobStimulusPeriod(OTHER_MUNICIPALITY_ID, ERRAND_ID, 24, body)).isEqualTo(periods);
	}

	// Decisions

	@Test
	void readDecisionTypesReadsTheInsatsTypes() {
		final var types = List.of(new DecisionType().code(153).category(0));
		when(lifecareIntegratorClientMock.getDecisionTypes(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 22)).thenReturn(new DecisionTypesResponse().decisionTypes(types));

		assertThat(lifecareIntegratorIntegration.readDecisionTypes(OTHER_MUNICIPALITY_ID, ERRAND_ID, 22)).isEqualTo(types);
	}

	@Test
	void readDecisionReasonsReadsTheTypesReasonsWithoutAnErrand() {
		final var reasons = List.of(new DecisionReason().code(19));
		when(lifecareIntegratorClientMock.getDecisionTypeReasons(OTHER_MUNICIPALITY_ID, null, SYSTEM_SENDER, 153)).thenReturn(new DecisionReasonsResponse().reasons(reasons));

		assertThat(lifecareIntegratorIntegration.readDecisionReasons(OTHER_MUNICIPALITY_ID, 153)).isEqualTo(reasons);
	}

	@Test
	void readDecisionReadsTheSavedDecision() {
		final var answer = new SavedDecision().id(98);
		when(lifecareIntegratorClientMock.getSavedDecision(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 98)).thenReturn(answer);

		assertThat(lifecareIntegratorIntegration.readDecision(OTHER_MUNICIPALITY_ID, ERRAND_ID, 98)).isSameAs(answer);
	}

	@Test
	void registerDecisionPostsTheRequestWithTheNormberakning() {
		final var body = new DecisionRequest().decisionTypeCode(153);
		final var answer = new CreateResponse().id(98);
		when(lifecareIntegratorClientMock.registerDecision(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 22, 25, body)).thenReturn(answer);

		assertThat(lifecareIntegratorIntegration.registerDecision(OTHER_MUNICIPALITY_ID, ERRAND_ID, 22, 25, body)).isSameAs(answer);
	}

	@Test
	void changeDecisionPutsTheRequestOnTheDecision() {
		final var body = new DecisionRequest().decisionTypeCode(153);

		lifecareIntegratorIntegration.changeDecision(OTHER_MUNICIPALITY_ID, ERRAND_ID, 98, body);

		verify(lifecareIntegratorClientMock).changeDecision(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 98, body);
	}

	// Payments

	@Test
	void readPaymentOptionsReadsTheInsatsOptions() {
		final var answer = new PaymentOptions();
		when(lifecareIntegratorClientMock.getPaymentOptions(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24)).thenReturn(answer);

		assertThat(lifecareIntegratorIntegration.readPaymentOptions(OTHER_MUNICIPALITY_ID, ERRAND_ID, 24)).isSameAs(answer);
	}

	@Test
	void readRegisteredPaymentsReadsTheInsatsPayments() {
		final var answer = List.of(new RegisteredPayment().id(4));
		when(lifecareIntegratorClientMock.getRegisteredPayments(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24)).thenReturn(new RegisteredPaymentsResponse().payments(answer));

		assertThat(lifecareIntegratorIntegration.readRegisteredPayments(OTHER_MUNICIPALITY_ID, ERRAND_ID, 24)).isEqualTo(answer);
	}

	@Test
	void registerPaymentPostsTheRequestOnTheInsats() {
		final var body = new RegisterPaymentRequest().amount(BigDecimal.ONE);
		final var answer = new CreateResponse().id(4);
		when(lifecareIntegratorClientMock.registerPayment(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24, body)).thenReturn(answer);

		assertThat(lifecareIntegratorIntegration.registerPayment(OTHER_MUNICIPALITY_ID, ERRAND_ID, 24, body)).isSameAs(answer);
	}

	// Calculations

	@Test
	void readNormCalculationCatalogueReadsTheInsatsCatalogue() {
		final var answer = new NormCalculationCatalogue().norms(List.of(new NormCalculationCatalogueEntry().id(1)));
		when(lifecareIntegratorClientMock.getNormCalculationCatalogue(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24)).thenReturn(answer);

		assertThat(lifecareIntegratorIntegration.readNormCalculationCatalogue(OTHER_MUNICIPALITY_ID, ERRAND_ID, 24)).isSameAs(answer);
	}

	@Test
	void readNormCalculationReadsTheCalculation() {
		final var answer = new NormCalculation().calculationId(31);
		when(lifecareIntegratorClientMock.getNormCalculation(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 31)).thenReturn(answer);

		assertThat(lifecareIntegratorIntegration.readNormCalculation(OTHER_MUNICIPALITY_ID, ERRAND_ID, 31)).isSameAs(answer);
		assertThat(lifecareIntegratorIntegration.readNormCalculation(OTHER_MUNICIPALITY_ID, ERRAND_ID, 32).getCalculationId()).isNull();
	}

	@Test
	void changeNormCalculationSendsTheChange() {
		final var change = new NormCalculationChange().finalize(true);
		final var answer = new NormCalculation().calculationId(31);
		when(lifecareIntegratorClientMock.changeNormCalculation(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 31, change)).thenReturn(answer);

		assertThat(lifecareIntegratorIntegration.changeNormCalculation(OTHER_MUNICIPALITY_ID, ERRAND_ID, 31, change)).isSameAs(answer);
		assertThat(lifecareIntegratorIntegration.changeNormCalculation(OTHER_MUNICIPALITY_ID, ERRAND_ID, 32, change).getCalculationId()).isNull();
	}

	@Test
	void readPreviousCalculationReadsThePersonsCalculationBeforeTheMonth() {
		final var answer = new Calculation().id(12);
		when(lifecareIntegratorClientMock.getPreviousCalculation(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, "party-1", "2026-09")).thenReturn(answer);

		assertThat(lifecareIntegratorIntegration.readPreviousCalculation(OTHER_MUNICIPALITY_ID, ERRAND_ID, "party-1", "2026-09")).containsSame(answer);
		assertThat(lifecareIntegratorIntegration.readPreviousCalculation(OTHER_MUNICIPALITY_ID, ERRAND_ID, "party-1", "2026-08")).isEmpty();
	}

	@Test
	void readLatestNormCalculationsReadsTheInsatsCalculations() {
		final var calculation = new LatestNormCalculation().calculationId(31).finalized(true);
		when(lifecareIntegratorClientMock.getLatestNormCalculations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24))
			.thenReturn(new LatestNormCalculationsResponse().calculations(List.of(calculation)));

		assertThat(lifecareIntegratorIntegration.readLatestNormCalculations(MUNICIPALITY_ID, ERRAND_ID, 24)).containsExactly(calculation);
	}

	@Test
	void deleteCalculationDeletesTheCalculation() {
		lifecareIntegratorIntegration.deleteCalculation(MUNICIPALITY_ID, ERRAND_ID, 31);

		verify(lifecareIntegratorClientMock).deleteCalculation(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 31);
	}

	// Journal notes and documents

	@Test
	void readRecordsReadsThePersonsRecordUnderTheAreas() {
		final var records = new RecordsResponse();
		when(lifecareIntegratorClientMock.getRecords(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, "party-1", List.of("EK"))).thenReturn(records);

		assertThat(lifecareIntegratorIntegration.readRecords(MUNICIPALITY_ID, ERRAND_ID, "party-1", List.of("EK"))).isSameAs(records);
	}

	@Test
	void theRecordBodiesAreReadUnderTheAreas() {
		final var note = new RecordBody().id(1).content("note");
		final var document = new RecordBody().id(3).content("document");
		when(lifecareIntegratorClientMock.getJournalNoteContents(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, "party-1", List.of("EK")))
			.thenReturn(new RecordContentsResponse().contents(List.of(note)));
		when(lifecareIntegratorClientMock.getDocumentContents(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, "party-1", List.of("EK")))
			.thenReturn(new RecordContentsResponse().contents(List.of(document)));

		assertThat(lifecareIntegratorIntegration.readJournalNoteContents(MUNICIPALITY_ID, ERRAND_ID, "party-1", List.of("EK"))).containsExactly(note);
		assertThat(lifecareIntegratorIntegration.readDocumentContents(MUNICIPALITY_ID, ERRAND_ID, "party-1", List.of("EK"))).containsExactly(document);
	}

	@Test
	void theRecordsAreReadAndChangedOnTheirIds() {
		final var change = new ChangeRecordRequest().content("text");
		final var note = new RecordContent().id(1);
		final var document = new RecordContent().id(3);
		when(lifecareIntegratorClientMock.getJournalNote(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, "party-1", 1, List.of("EK"))).thenReturn(note);
		when(lifecareIntegratorClientMock.getDocument(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, "party-1", 3, List.of("EK"))).thenReturn(document);
		when(lifecareIntegratorClientMock.changeJournalNote(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, "party-1", 1, List.of("EK"), change)).thenReturn(note);
		when(lifecareIntegratorClientMock.changeDocument(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, "party-1", 3, List.of("EK"), change)).thenReturn(document);

		assertThat(lifecareIntegratorIntegration.readJournalNote(MUNICIPALITY_ID, ERRAND_ID, "party-1", 1, List.of("EK"))).isSameAs(note);
		assertThat(lifecareIntegratorIntegration.readDocument(MUNICIPALITY_ID, ERRAND_ID, "party-1", 3, List.of("EK"))).isSameAs(document);
		assertThat(lifecareIntegratorIntegration.changeJournalNote(MUNICIPALITY_ID, ERRAND_ID, "party-1", 1, List.of("EK"), change)).isSameAs(note);
		assertThat(lifecareIntegratorIntegration.changeDocument(MUNICIPALITY_ID, ERRAND_ID, "party-1", 3, List.of("EK"), change)).isSameAs(document);
	}

	@Test
	void theRecordTypesAreReadOnTheInsats() {
		final var noteType = new JournalNoteType().code(1);
		final var documentType = new DocumentType().code(2);
		when(lifecareIntegratorClientMock.getJournalNoteTypes(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 2)).thenReturn(new JournalNoteTypesResponse().noteTypes(List.of(noteType)));
		when(lifecareIntegratorClientMock.getDocumentTypes(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 2)).thenReturn(new DocumentTypesResponse().documentTypes(List.of(documentType)));

		assertThat(lifecareIntegratorIntegration.readJournalNoteTypes(MUNICIPALITY_ID, ERRAND_ID, 2)).containsExactly(noteType);
		assertThat(lifecareIntegratorIntegration.readDocumentTypes(MUNICIPALITY_ID, ERRAND_ID, 2)).containsExactly(documentType);
	}

	@Test
	void theRecordsAreCreatedOnTheInsatsAnsweringTheirIds() {
		final var note = new CreateJournalNoteRequest().noteTypeCode(1).content("text");
		final var document = new CreateDocumentRequest().documentTypeCode(2).content("text");
		when(lifecareIntegratorClientMock.createJournalNote(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 2, note)).thenReturn(new CreateResponse().id(138));
		when(lifecareIntegratorClientMock.createDocument(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 2, document)).thenReturn(null);

		assertThat(lifecareIntegratorIntegration.createJournalNote(MUNICIPALITY_ID, ERRAND_ID, 2, note)).contains(138);
		assertThat(lifecareIntegratorIntegration.createDocument(MUNICIPALITY_ID, ERRAND_ID, 2, document)).isEmpty();
	}

	// Prints

	@Test
	void thePrintsAreLifecaresPdfUnchanged() {
		final var decision = "%PDF-1.7 beslut".getBytes(StandardCharsets.UTF_8);
		final var document = "%PDF-1.7 dokument".getBytes(StandardCharsets.UTF_8);
		final var calculation = "%PDF-1.7 beräkning".getBytes(StandardCharsets.UTF_8);
		when(lifecareIntegratorClientMock.printDecision(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 98)).thenReturn(decision);
		when(lifecareIntegratorClientMock.printDocument(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 3)).thenReturn(document);
		when(lifecareIntegratorClientMock.printCalculation(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 31)).thenReturn(calculation);

		assertThat(lifecareIntegratorIntegration.printDecision(MUNICIPALITY_ID, ERRAND_ID, 98)).isEqualTo(decision);
		assertThat(lifecareIntegratorIntegration.printDocument(MUNICIPALITY_ID, ERRAND_ID, 3)).isEqualTo(document);
		assertThat(lifecareIntegratorIntegration.printCalculation(MUNICIPALITY_ID, ERRAND_ID, 31)).isEqualTo(calculation);
	}

	@Test
	void anAnswerThatIsNotAPdfIsABadGateway() {
		when(lifecareIntegratorClientMock.printDecision(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 98)).thenReturn("<html>".getBytes(StandardCharsets.UTF_8));

		assertThatThrownBy(() -> lifecareIntegratorIntegration.printDecision(MUNICIPALITY_ID, ERRAND_ID, 98))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY);
				assertThat(problem.getDetail()).isEqualTo("Lifecare did not answer with a PDF");
			});
	}

	@Test
	void anEmptyPrintIsABadGateway() {
		when(lifecareIntegratorClientMock.printDocument(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 3)).thenReturn(null);
		when(lifecareIntegratorClientMock.printCalculation(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 31)).thenReturn("%PD".getBytes(StandardCharsets.UTF_8));

		assertThatThrownBy(() -> lifecareIntegratorIntegration.printDocument(MUNICIPALITY_ID, ERRAND_ID, 3))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY));
		assertThatThrownBy(() -> lifecareIntegratorIntegration.printCalculation(MUNICIPALITY_ID, ERRAND_ID, 31))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY));
	}

	// Answers and errors

	@Test
	void aRefusalFromTheIntegratorPassesUnchanged() {
		final var refusal = Problem.valueOf(UNPROCESSABLE_CONTENT, "Datum i framtiden");
		final var body = new CreateReminderRequest();
		doThrow(refusal).when(lifecareIntegratorClientMock).createReminder(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53, body);

		assertThatThrownBy(() -> lifecareIntegratorIntegration.createReminder(OTHER_MUNICIPALITY_ID, ERRAND_ID, 53, body)).isSameAs(refusal);
	}

	@Test
	void anIntegratorThatCannotBeReachedIsABadGateway() {
		when(lifecareIntegratorClientMock.getLatestNormCalculations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53)).thenThrow(new IllegalStateException("connection reset"));

		assertThatThrownBy(() -> lifecareIntegratorIntegration.readLatestNormCalculations(MUNICIPALITY_ID, ERRAND_ID, 53))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY));
	}

	@Test
	void aTimeoutIsABadGateway() {
		final var timeout = new RetryableException(-1, "Read timed out", Request.HttpMethod.GET, (Long) null,
			Request.create(Request.HttpMethod.GET, "http://integrator", Map.of(), null, StandardCharsets.UTF_8, null));
		when(lifecareIntegratorClientMock.getLatestNormCalculations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53)).thenThrow(timeout);

		assertThatThrownBy(() -> lifecareIntegratorIntegration.readLatestNormCalculations(MUNICIPALITY_ID, ERRAND_ID, 53))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY);
				assertThat(problem.getDetail()).isEqualTo("The call to lifecare-integrator failed (RetryableException)");
			});
	}

	@Test
	void anAnswerWithoutABodyIsAnEmptyList() {
		when(lifecareIntegratorClientMock.getLatestNormCalculations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53)).thenReturn(null);

		assertThat(lifecareIntegratorIntegration.readLatestNormCalculations(MUNICIPALITY_ID, ERRAND_ID, 53)).isEmpty();
	}
}
