package se.sundsvall.caremanagement.lifecare.professionalweb;

import generated.se.sundsvall.lifecareintegrator.CreateResponse;
import generated.se.sundsvall.lifecareintegrator.PaymentOptions;
import generated.se.sundsvall.lifecareintegrator.RegisterPaymentRequest;
import generated.se.sundsvall.lifecareintegrator.RegisteredPayment;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorClient;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;
import static se.sundsvall.caremanagement.lifecare.integration.integrator.IntegratorSender.SYSTEM_SENDER;

/**
 * The ProfessionalWeb client against lifecare-integrator's resources. Only the Feign client is mocked.
 */
@ExtendWith(MockitoExtension.class)
class ProfessionalWebClientTest {

	private static final String ERRAND_ID = "b82bd8ac-1507-4d9a-958d-369261eecc15";

	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final String MUNICIPALITY_ID = "2281";

	@Mock
	private LifecareIntegratorClient integrator;

	private ProfessionalWebClient client;

	@BeforeEach
	void setUp() {
		client = new ProfessionalWebClient(integrator);
	}

	@AfterEach
	void verifyNoUnexpectedCalls() {
		verifyNoMoreInteractions(integrator);
	}

	private static JsonNode json(final String text) {
		return JSON.readTree(text);
	}

	// Reminders

	@Test
	void listRemindersReadsTheInsatsReminders() {
		final var answer = json("{\"reminders\":[{\"reminderId\":40}]}");
		when(integrator.listReminders(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53)).thenReturn(answer);

		assertThat(client.listReminders(ERRAND_ID, 53)).isEqualTo(answer);
	}

	@Test
	void readReminderProposalReadsTheInsatsProposal() {
		final var answer = json("{\"reminderForAdd\":{}}");
		when(integrator.readReminderProposal(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53)).thenReturn(answer);

		assertThat(client.readReminderProposal(ERRAND_ID, 53)).isEqualTo(answer);
	}

	@Test
	void readReminderReadsTheReminder() {
		final var answer = json("{\"reminder\":{\"reminderId\":40}}");
		when(integrator.readReminder(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 40)).thenReturn(answer);

		assertThat(client.readReminder(ERRAND_ID, 40)).isEqualTo(answer);
	}

	@Test
	void createReminderPostsTheBodyAsItIs() {
		final var body = json("{\"text\":\"Hej\"}");
		final var answer = json("{\"reminderId\":41}");
		when(integrator.createReminder(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, body)).thenReturn(answer);

		assertThat(client.createReminder(ERRAND_ID, body)).isEqualTo(answer);
	}

	@Test
	void updateReminderPutsTheBodyOnTheReminder() {
		final var body = json("{\"reminderId\":40}");

		client.updateReminder(ERRAND_ID, 40, body);

		verify(integrator).updateReminder(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 40, body);
	}

	@Test
	void removeReminderRemovesTheReminder() {
		client.removeReminder(ERRAND_ID, 40);

		verify(integrator).removeReminder(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 40);
	}

	// Job stimulus

	@Test
	void readJobStimulusReadsTheInsatsPeriods() {
		final var answer = json("{\"applicant\":[]}");
		when(integrator.readJobStimulus(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24)).thenReturn(answer);

		assertThat(client.readJobStimulus(ERRAND_ID, 24)).isEqualTo(answer);
	}

	@Test
	void readJobStimulusEndDateAsksWithTheStartDate() {
		final var answer = json("\"2030-01-14\"");
		when(integrator.readJobStimulusEndDate(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, "2028-01-15")).thenReturn(answer);

		assertThat(client.readJobStimulusEndDate(ERRAND_ID, "2028-01-15")).isEqualTo(answer);
	}

	@Test
	void saveJobStimulusPostsTheBodyAsItIs() {
		final var body = json("{\"applicant\":[]}");
		final var answer = json("{\"applicant\":[{\"jobStimulusId\":110}]}");
		when(integrator.saveJobStimulus(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, body)).thenReturn(answer);

		assertThat(client.saveJobStimulus(ERRAND_ID, body)).isEqualTo(answer);
	}

	// Decisions

	@Test
	void readDecisionProposalAsksWithTheAmountTypeAndTheCalculation() {
		final var answer = json("{\"decision\":{}}");
		when(integrator.readDecisionProposal(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 22, "TotalSum", 25)).thenReturn(answer);

		assertThat(client.readDecisionProposal(ERRAND_ID, 22, "TotalSum", 25)).isEqualTo(answer);
	}

	@Test
	void readDecisionReasonsReadsTheDecisionCodesReasons() {
		final var answer = json("[{\"id\":1}]");
		when(integrator.readDecisionReasons(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 153)).thenReturn(answer);

		assertThat(client.readDecisionReasons(ERRAND_ID, 153)).isEqualTo(answer);
	}

	@Test
	void readDecisionReadsTheDecision() {
		final var answer = json("{\"decisionId\":98}");
		when(integrator.readDecision(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 98)).thenReturn(answer);

		assertThat(client.readDecision(ERRAND_ID, 98)).isEqualTo(answer);
	}

	@Test
	void createDecisionPostsTheBodyOnTheInsats() {
		final var body = json("{\"decisionCode\":153}");
		final var answer = json("{\"decisionId\":98}");
		when(integrator.createDecision(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 2, body)).thenReturn(answer);

		assertThat(client.createDecision(ERRAND_ID, 2, body)).isEqualTo(answer);
	}

	@Test
	void updateDecisionPutsTheBodyOnTheDecision() {
		final var body = json("{\"decisionId\":98}");
		final var answer = json("{\"decisionId\":98,\"saved\":true}");
		when(integrator.updateDecision(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 98, body)).thenReturn(answer);

		assertThat(client.updateDecision(ERRAND_ID, 98, body)).isEqualTo(answer);
	}

	// Payments

	@Test
	void readPaymentOptionsReadsTheInsatsOptions() {
		final var answer = new PaymentOptions();
		when(integrator.getPaymentOptions(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24)).thenReturn(answer);

		assertThat(client.readPaymentOptions(ERRAND_ID, 24)).isSameAs(answer);
	}

	@Test
	void readRegisteredPaymentsReadsTheInsatsPayments() {
		final var answer = List.of(new RegisteredPayment().id(4));
		when(integrator.getRegisteredPayments(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24)).thenReturn(answer);

		assertThat(client.readRegisteredPayments(ERRAND_ID, 24)).isEqualTo(answer);
	}

	@Test
	void readRegisteredPaymentsIsEmptyWithoutAnAnswer() {
		when(integrator.getRegisteredPayments(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24)).thenReturn(null);

		assertThat(client.readRegisteredPayments(ERRAND_ID, 24)).isEmpty();
	}

	@Test
	void registerPaymentPostsTheRequestOnTheInsats() {
		final var body = new RegisterPaymentRequest().amount(BigDecimal.ONE);
		final var answer = new CreateResponse().id(4);
		when(integrator.registerPayment(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24, body)).thenReturn(answer);

		assertThat(client.registerPayment(ERRAND_ID, 24, body)).isSameAs(answer);
	}

	// Calculations

	@Test
	void readCalculationProposalReadsTheInsatsUnderlag() {
		final var answer = json("{\"calculation\":{}}");
		when(integrator.readCalculationProposal(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24)).thenReturn(answer);

		assertThat(client.readCalculationProposal(ERRAND_ID, 24)).isEqualTo(answer);
	}

	@Test
	void listLatestCalculationsReadsTheInsatsCalculations() {
		final var answer = json("[{\"calculationId\":31}]");
		when(integrator.listLatestCalculations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24)).thenReturn(answer);

		assertThat(client.listLatestCalculations(ERRAND_ID, 24)).isEqualTo(answer);
	}

	@Test
	void readCalculationReadsTheCalculation() {
		final var answer = json("{\"calculationId\":31}");
		when(integrator.readCalculation(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 31)).thenReturn(answer);

		assertThat(client.readCalculation(ERRAND_ID, 31)).isEqualTo(answer);
	}

	@Test
	void readCalculationForEditReadsTheCalculationForEdit() {
		final var answer = json("{\"calculation\":{\"calculationId\":31}}");
		when(integrator.readCalculationForEdit(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 31)).thenReturn(answer);

		assertThat(client.readCalculationForEdit(ERRAND_ID, 31)).isEqualTo(answer);
	}

	@Test
	void theComputationsPostTheirBodiesAsTheyAre() {
		final var body = json("{\"normId\":1}");
		when(integrator.placePersons(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, body)).thenReturn(json("{\"placed\":1}"));
		when(integrator.readAmount(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, body)).thenReturn(json("{\"amount\":1300}"));
		when(integrator.readSharedCost(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, body)).thenReturn(json("2030"));
		when(integrator.readJobStimuliForCalculation(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, body)).thenReturn(json("{\"marked\":1}"));

		assertThat(client.placePersons(ERRAND_ID, body)).isEqualTo(json("{\"placed\":1}"));
		assertThat(client.readAmount(ERRAND_ID, body)).isEqualTo(json("{\"amount\":1300}"));
		assertThat(client.readSharedCost(ERRAND_ID, body)).isEqualTo(json("2030"));
		assertThat(client.readJobStimuliForCalculation(ERRAND_ID, body)).isEqualTo(json("{\"marked\":1}"));
	}

	@Test
	void createCalculationPostsTheBodyOnTheInsats() {
		final var body = json("{\"calculation\":{}}");
		final var answer = json("{\"calculationId\":31}");
		when(integrator.createServiceCalculation(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24, body)).thenReturn(answer);

		assertThat(client.createCalculation(ERRAND_ID, 24, body)).isEqualTo(answer);
	}

	@Test
	void updateCalculationPutsTheBodyOnTheCalculation() {
		final var body = json("{\"calculation\":{}}");
		final var answer = json("{\"calculationId\":31}");
		when(integrator.updateCalculation(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 31, body)).thenReturn(answer);

		assertThat(client.updateCalculation(ERRAND_ID, 31, body)).isEqualTo(answer);
	}

	@Test
	void deleteCalculationDeletesTheCalculation() {
		client.deleteCalculation(ERRAND_ID, 31);

		verify(integrator).deleteCalculation(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 31);
	}

	// Journal notes and documents

	@Test
	void listDocumentsReadsThePersonsRecordByPartyId() {
		final var answer = json("{\"documentModels\":[]}");
		when(integrator.listDocuments(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, "party-1")).thenReturn(answer);

		assertThat(client.listDocuments(ERRAND_ID, "party-1")).isEqualTo(answer);
	}

	@Test
	void theRecordsAreReadInViewModeOrForEdit() {
		when(integrator.readJournalNote(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 1)).thenReturn(json("{\"view\":\"note\"}"));
		when(integrator.readJournalNoteForEdit(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 1)).thenReturn(json("{\"edit\":\"note\"}"));
		when(integrator.readDocument(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 3)).thenReturn(json("{\"view\":\"document\"}"));
		when(integrator.readDocumentForEdit(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 3)).thenReturn(json("{\"edit\":\"document\"}"));

		assertThat(client.readJournalNote(ERRAND_ID, 1)).isEqualTo(json("{\"view\":\"note\"}"));
		assertThat(client.readJournalNoteForEdit(ERRAND_ID, 1)).isEqualTo(json("{\"edit\":\"note\"}"));
		assertThat(client.readDocument(ERRAND_ID, 3)).isEqualTo(json("{\"view\":\"document\"}"));
		assertThat(client.readDocumentForEdit(ERRAND_ID, 3)).isEqualTo(json("{\"edit\":\"document\"}"));
	}

	@Test
	void theProposalsAreReadOnTheInsats() {
		when(integrator.readJournalNoteProposal(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 2)).thenReturn(json("{\"documentJournalNote\":{}}"));
		when(integrator.readDocumentProposal(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 2)).thenReturn(json("{\"document\":{}}"));

		assertThat(client.readJournalNoteProposal(ERRAND_ID, 2)).isEqualTo(json("{\"documentJournalNote\":{}}"));
		assertThat(client.readDocumentProposal(ERRAND_ID, 2)).isEqualTo(json("{\"document\":{}}"));
	}

	@Test
	void theRecordsAreCreatedWithTheirBodiesAsTheyAre() {
		final var body = json("{\"title\":\"Anteckning\"}");
		when(integrator.createJournalNote(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, body)).thenReturn(json("{\"id\":138}"));
		when(integrator.createDocument(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, body)).thenReturn(json("{\"id\":139}"));

		assertThat(client.createJournalNote(ERRAND_ID, body)).isEqualTo(json("{\"id\":138}"));
		assertThat(client.createDocument(ERRAND_ID, body)).isEqualTo(json("{\"id\":139}"));
	}

	@Test
	void theRecordsAreUpdatedOnTheirIds() {
		final var body = json("{\"documentId\":1}");
		when(integrator.updateJournalNote(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 1, body)).thenReturn(json("{\"saved\":\"note\"}"));
		when(integrator.updateDocument(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 3, body)).thenReturn(json("{\"saved\":\"document\"}"));

		assertThat(client.updateJournalNote(ERRAND_ID, 1, body)).isEqualTo(json("{\"saved\":\"note\"}"));
		assertThat(client.updateDocument(ERRAND_ID, 3, body)).isEqualTo(json("{\"saved\":\"document\"}"));
	}

	// Prints

	@Test
	void thePrintsAreLifecaresPdfUnchanged() {
		final var decision = "%PDF-1.7 beslut".getBytes(StandardCharsets.UTF_8);
		final var document = "%PDF-1.7 dokument".getBytes(StandardCharsets.UTF_8);
		final var calculation = "%PDF-1.7 beräkning".getBytes(StandardCharsets.UTF_8);
		when(integrator.printDecision(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 98)).thenReturn(decision);
		when(integrator.printDocument(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 3)).thenReturn(document);
		when(integrator.printCalculation(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 31)).thenReturn(calculation);

		assertThat(client.printDecision(ERRAND_ID, 98)).isEqualTo(decision);
		assertThat(client.printDocument(ERRAND_ID, 3)).isEqualTo(document);
		assertThat(client.printCalculation(ERRAND_ID, 31)).isEqualTo(calculation);
	}

	@Test
	void anAnswerThatIsNotAPdfIsABadGateway() {
		when(integrator.printDecision(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 98)).thenReturn("<html>".getBytes(StandardCharsets.UTF_8));

		assertThatThrownBy(() -> client.printDecision(ERRAND_ID, 98))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY);
				assertThat(problem.getDetail()).isEqualTo("Lifecare did not answer with a PDF");
			});
	}

	@Test
	void anEmptyPrintIsABadGateway() {
		when(integrator.printDocument(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 3)).thenReturn(null);
		when(integrator.printCalculation(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 31)).thenReturn("%PD".getBytes(StandardCharsets.UTF_8));

		assertThatThrownBy(() -> client.printDocument(ERRAND_ID, 3))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY));
		assertThatThrownBy(() -> client.printCalculation(ERRAND_ID, 31))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY));
	}

	@Test
	void aPrintFromAnIntegratorThatCannotBeReachedIsABadGateway() {
		when(integrator.printCalculation(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 31)).thenThrow(new IllegalStateException("connection reset"));

		assertThatThrownBy(() -> client.printCalculation(ERRAND_ID, 31))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY);
				assertThat(problem.getDetail()).isEqualTo("The call to lifecare-integrator failed (IllegalStateException)");
			});
	}

	@Test
	void aPrintTheIntegratorRefusesPassesItsProblemOn() {
		final var notFound = Problem.valueOf(NOT_FOUND, "Beslutet finns inte");
		when(integrator.printDecision(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 98)).thenThrow(notFound);

		assertThatThrownBy(() -> client.printDecision(ERRAND_ID, 98)).isSameAs(notFound);
	}

	// Answers and errors

	@Test
	void anEmptyAnswerIsAMissingNode() {
		when(integrator.createReminder(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, json("{}"))).thenReturn(null);

		assertThat(client.createReminder(ERRAND_ID, json("{}")).isMissingNode()).isTrue();
	}

	@Test
	void aRefusalFromTheIntegratorPassesUnchanged() {
		final var refusal = Problem.valueOf(UNPROCESSABLE_CONTENT, "Datum i framtiden");
		when(integrator.createReminder(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, json("{}"))).thenThrow(refusal);

		assertThatThrownBy(() -> client.createReminder(ERRAND_ID, json("{}"))).isSameAs(refusal);
	}

	@Test
	void aNotFoundFromTheIntegratorPassesUnchanged() {
		final var notFound = Problem.valueOf(NOT_FOUND, "Bevakningen finns inte");
		doThrow(notFound).when(integrator).removeReminder(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 40);

		assertThatThrownBy(() -> client.removeReminder(ERRAND_ID, 40)).isSameAs(notFound);
	}

	@Test
	void anIntegratorThatCannotBeReachedIsABadGateway() {
		when(integrator.listReminders(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53)).thenThrow(new IllegalStateException("connection reset"));

		assertThatThrownBy(() -> client.listReminders(ERRAND_ID, 53))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY));
	}
}
