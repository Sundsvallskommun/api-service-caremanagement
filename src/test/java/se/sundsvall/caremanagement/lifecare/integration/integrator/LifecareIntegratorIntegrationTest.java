package se.sundsvall.caremanagement.lifecare.integration.integrator;

import feign.Request;
import feign.RetryableException;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedAktualiseringDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedAktualiseringsOrganizationDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedDecisionDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedPersonDTO;
import generated.se.sundsvall.lifecarefamilycare.PostCalculationBodyRequest;
import generated.se.sundsvall.lifecareintegrator.Actualisation;
import generated.se.sundsvall.lifecareintegrator.ActualisationProposal;
import generated.se.sundsvall.lifecareintegrator.AddJobStimulusPeriodRequest;
import generated.se.sundsvall.lifecareintegrator.Calculation;
import generated.se.sundsvall.lifecareintegrator.CalculationExpense;
import generated.se.sundsvall.lifecareintegrator.CalculationIncome;
import generated.se.sundsvall.lifecareintegrator.CalculationPerson;
import generated.se.sundsvall.lifecareintegrator.CalculationProposal;
import generated.se.sundsvall.lifecareintegrator.ChangeRecordRequest;
import generated.se.sundsvall.lifecareintegrator.ChangeReminderRequest;
import generated.se.sundsvall.lifecareintegrator.CreateCalculationRequest;
import generated.se.sundsvall.lifecareintegrator.CreateDocumentRequest;
import generated.se.sundsvall.lifecareintegrator.CreateJournalNoteRequest;
import generated.se.sundsvall.lifecareintegrator.CreateNormCalculationRequest;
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
import generated.se.sundsvall.lifecareintegrator.PagingMetaData;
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
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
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
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.dept44.support.Identifier;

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
import static org.springframework.http.HttpStatus.NOT_FOUND;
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

	/**
	 * The household roster is the reason this route exists at all, so the person mapping earns its own assertion: the
	 * party id has to land in {@code personId}, which is the field the lifecare services filter on. Dropping it empties
	 * the roster without an error.
	 *
	 * <p>
	 * Split from a single 34-assertion test (SonarCloud java:S5961) into one method per mapped aspect, so each
	 * stays well under the 25-assertion ceiling while every original assertion still runs.
	 */
	@Test
	void getCalculationsMapsThePagingMetadata() {
		final var result = actOnFullCalculationsResponse();

		assertThat(result.getPageNumber()).isEqualTo(1);
		assertThat(result.getPageSize()).isEqualTo(20);
		assertThat(result.getTotalNumberOfPages()).isEqualTo(3);
		assertThat(result.getTotalNumberOfRecords()).isEqualTo(42);
	}

	@Test
	void getCalculationsMapsTheCalculationFields() {
		final var result = actOnFullCalculationsResponse();

		assertThat(result.getResult()).singleElement().satisfies(calculation -> {
			assertThat(calculation.getId()).isEqualTo(5012);
			assertThat(calculation.getNorm()).isEqualTo("Riksnorm 2026");
			assertThat(calculation.getFromDate()).isEqualTo("2026-06-01");
			assertThat(calculation.getToDate()).isEqualTo("2026-06-30");
			assertThat(calculation.getNormSum()).isEqualTo(12345.0);
			assertThat(calculation.getIncomeSum()).isEqualTo(8000.0);
			assertThat(calculation.getTotalSum()).isEqualTo(-2155.0);
			assertThat(calculation.getExpenseSum()).isNull();
			assertThat(calculation.getInvestigationId()).isEqualTo(77);
			assertThat(calculation.getServiceId()).isEqualTo(88);
			assertThat(calculation.getConnectedApplication()).isEqualTo(99);
			assertThat(calculation.getFinal()).isTrue();
		});
	}

	@Test
	void getCalculationsMapsThePersonDetails() {
		final var result = actOnFullCalculationsResponse();

		assertThat(result.getResult()).singleElement().satisfies(calculation -> assertThat(calculation.getCalculationPersonDTOs()).singleElement().satisfies(person -> {
			assertThat(person.getPersonId()).isEqualTo(PARTY_ID);
			assertThat(person.getName()).isEqualTo("Berit Berg");
			assertThat(person.getAmount()).isEqualTo(3160.0);
			assertThat(person.getDeviationFromDate()).isEqualTo("2026-06-10");
			assertThat(person.getDeviationToDate()).isNull();
		}));
	}

	@Test
	void getCalculationsMapsTheIncomeDetails() {
		final var result = actOnFullCalculationsResponse();

		assertThat(result.getResult()).singleElement().satisfies(calculation -> assertThat(calculation.getCalculationIncomesDTOs()).singleElement().satisfies(income -> {
			assertThat(income.getType()).isEqualTo("Lön efter skatt");
			assertThat(income.getAmountApplicant()).isEqualTo(8000.0);
			assertThat(income.getAmountCoApplicant()).isNull();
		}));
	}

	@Test
	void getCalculationsMapsTheExpenseDetails() {
		final var result = actOnFullCalculationsResponse();

		assertThat(result.getResult()).singleElement().satisfies(calculation -> assertThat(calculation.getCalculationExpensesDTOs()).singleElement().satisfies(expense -> {
			assertThat(expense.getType()).isEqualTo("Hyra");
			assertThat(expense.getAppliedAmount()).isEqualTo(6500.0);
		}));
	}

	@Test
	void getCalculationsMapsTheSpecialExpenseDetails() {
		final var result = actOnFullCalculationsResponse();

		assertThat(result.getResult()).singleElement().satisfies(calculation -> assertThat(calculation.getCalculationSpecialExpensesDTOs()).singleElement().satisfies(expense -> {
			assertThat(expense.getType()).isEqualTo("Tandvård");
			assertThat(expense.getApprovedAmount()).isEqualTo(450.0);
		}));
	}

	private generated.se.sundsvall.lifecarefamilycare.ApiPaginationCompositePersonBasedCalculationDTO actOnFullCalculationsResponse() {
		when(lifecareIntegratorClientMock.getCalculations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END)).thenReturn(new PagedCalculationResponse()
			.meta(new PagingMetaData().page(1).limit(20).totalPages(3).totalRecords(42L))
			.calculations(List.of(new Calculation()
				.id(5012)
				.norm("Riksnorm 2026")
				.fromDate(LocalDate.of(2026, JUNE, 1))
				.toDate(LocalDate.of(2026, JUNE, 30))
				.normSum(BigDecimal.valueOf(12345.0))
				.incomeSum(BigDecimal.valueOf(8000.0))
				.totalSum(BigDecimal.valueOf(-2155.0))
				.investigationId(77)
				.serviceId(88)
				.connectedApplication(99)
				.finalCalculation(true)
				.persons(List.of(new CalculationPerson()
					.partyId(PARTY_ID)
					.name("Berit Berg")
					.amount(BigDecimal.valueOf(3160.0))
					.deviationFromDate(LocalDate.of(2026, JUNE, 10))))
				.incomes(List.of(new CalculationIncome().type("Lön efter skatt").amountApplicant(BigDecimal.valueOf(8000.0))))
				.expenses(List.of(new CalculationExpense().type("Hyra").appliedAmount(BigDecimal.valueOf(6500.0))))
				.specialExpenses(List.of(new CalculationExpense().type("Tandvård").approvedAmount(BigDecimal.valueOf(450.0)))))));

		return lifecareIntegratorIntegration.getCalculations(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END);
	}

	@Test
	void getCalculationsWithNoResponseYieldsAnEmptyResultRatherThanNull() {
		when(lifecareIntegratorClientMock.getCalculations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END)).thenReturn(null);

		final var result = lifecareIntegratorIntegration.getCalculations(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END);

		assertThat(result.getResult()).isEmpty();
		assertThat(result.getPageNumber()).isNull();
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

	// ---- The remaining ported reads ---------------------------------------------------------------------------------
	//
	// The field-by-field translation is IntegratorCaseMapperTest's job; what matters here is that each operation
	// passes the party id straight through and hands the mapped result back.

	@Test
	void getDecisionsGoesThroughTheIntegrator() {
		when(lifecareIntegratorClientMock.getDecisions(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END)).thenReturn(new DecisionsResponse()
			.decisions(List.of(new Decision().source(FAMILY_CARE).decisionId("4711"))));

		assertThat(lifecareIntegratorIntegration.getDecisions(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END).getResult())
			.singleElement().extracting(PersonBasedDecisionDTO::getId).isEqualTo(4711);
		verify(lifecareIntegratorClientMock).getDecisions(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END);
	}

	@Test
	void getActualisationsGoesThroughTheIntegrator() {
		when(lifecareIntegratorClientMock.getActualisations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END)).thenReturn(new PagedActualisationResponse()
			.actualisations(List.of(new Actualisation().id(12))));

		assertThat(lifecareIntegratorIntegration.getActualisations(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END).getResult())
			.singleElement().extracting(PersonBasedAktualiseringDTO::getPersonId).isEqualTo(PARTY_ID);
		verify(lifecareIntegratorClientMock).getActualisations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END);
	}

	@Test
	void getPaymentsGoesThroughTheIntegrator() {
		when(lifecareIntegratorClientMock.getPayments(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END)).thenReturn(new PagedPaymentResponse()
			.payments(List.of(new Payment().id(9))));

		assertThat(lifecareIntegratorIntegration.getPayments(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END).getResult()).hasSize(1);
		verify(lifecareIntegratorClientMock).getPayments(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END);
	}

	@Test
	void getDocumentsGoesThroughTheIntegrator() {
		when(lifecareIntegratorClientMock.getDocuments(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END)).thenReturn(new PagedDocumentResponse()
			.documents(List.of(new DocumentMetadata().id("doc-1"))));

		assertThat(lifecareIntegratorIntegration.getDocuments(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID, START, END).getResult()).hasSize(1);
		verify(lifecareIntegratorClientMock).getDocuments(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID, START, END);
	}

	/** Document content is fetched by document id, so there is no person to resolve. */
	@Test
	void getDocumentContentNeedsNoPartyId() {
		final var content = "%PDF-1.7".getBytes(UTF_8);
		when(lifecareIntegratorClientMock.getDocumentContent(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, "doc-1")).thenReturn(content);

		assertThat(lifecareIntegratorIntegration.getDocumentContent(MUNICIPALITY_ID, ERRAND_ID, "doc-1")).isEqualTo(content);
	}

	@Test
	void getPersonGoesThroughTheIntegrator() {
		when(lifecareIntegratorClientMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID)).thenReturn(new Person().name("Berit Berg").addressProtection(true));

		assertThat(lifecareIntegratorIntegration.getPerson(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID))
			.returns(PARTY_ID, PersonBasedPersonDTO::getPersonId)
			.returns("Berit Berg", PersonBasedPersonDTO::getName)
			.returns(true, PersonBasedPersonDTO::getAddressProtection);
	}

	private static ThrowableProblem integratorAnswered(final int status, final String body) {
		return decode(new LifecareIntegratorErrorDecoder(), status, body);
	}

	@Test
	void getPersonIsNullWhenLifecareHoldsNoSuchPerson() {
		// A first-time applicant: the integrator answers 404 No person found. That is an answer, not a failure.
		when(lifecareIntegratorClientMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID)).thenThrow(integratorAnswered(404,
			"{\"title\":\"Not Found\",\"status\":404,\"detail\":\"No person found for partyId '" + PARTY_ID + "'\"}"));

		assertThat(lifecareIntegratorIntegration.getPerson(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID)).isNull();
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
	void getPersonStillFailsWhenTheIntegratorAnswers5xx() {
		when(lifecareIntegratorClientMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID)).thenThrow(integratorAnswered(500,
			"{\"title\":\"Internal Server Error\",\"status\":500,\"detail\":\"No person found for partyId '" + PARTY_ID + "'\"}"));

		assertThatThrownBy(() -> lifecareIntegratorIntegration.getPerson(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY);
	}

	@Test
	void getPersonStillFailsWhenTheIntegratorRefusesTheCall() {
		when(lifecareIntegratorClientMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID)).thenThrow(integratorAnswered(403, null));

		assertThatThrownBy(() -> lifecareIntegratorIntegration.getPerson(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY);
	}

	@Test
	void getPersonStillFailsOnATransportFailure() {
		when(lifecareIntegratorClientMock.getPerson(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID)).thenThrow(new IllegalStateException("GET /2281/person?partyId=" + PARTY_ID));

		assertThatThrownBy(() -> lifecareIntegratorIntegration.getPerson(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY)
			.hasMessageContaining("IllegalStateException")
			.hasMessageNotContaining(PARTY_ID);
	}

	@Test
	void getCalculationProposalGoesThroughTheIntegrator() {
		when(lifecareIntegratorClientMock.getCalculationProposal(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID)).thenReturn(new CalculationProposal().actualisationMandatory(true));

		assertThat(lifecareIntegratorIntegration.getCalculationProposal(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID).getAktualiseringMandatory()).isTrue();
		verify(lifecareIntegratorClientMock).getCalculationProposal(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID);
	}

	@Test
	void getActualisationProposalGoesThroughTheIntegrator() {
		when(lifecareIntegratorClientMock.getActualisationProposal(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID)).thenReturn(new ActualisationProposal()
			.organizations(List.of(new Organization().name("IFO Ekonomiskt bistånd"))));

		assertThat(lifecareIntegratorIntegration.getActualisationProposal(MUNICIPALITY_ID, ERRAND_ID, PARTY_ID).getOrganizations())
			.singleElement().extracting(PersonBasedAktualiseringsOrganizationDTO::getName).isEqualTo("IFO Ekonomiskt bistånd");
		verify(lifecareIntegratorClientMock).getActualisationProposal(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, PARTY_ID);
	}

	// ---- Writes -----------------------------------------------------------------------------------------------------

	@Test
	void createCalculationPassesTheApplicantsPartyIdAndReturnsTheCreatedId() {
		when(lifecareIntegratorClientMock.createCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(SYSTEM_SENDER), any())).thenReturn(new CreateResponse().id(5012));

		final var created = lifecareIntegratorIntegration.createCalculation(MUNICIPALITY_ID, ERRAND_ID, completeCalculationBody());

		assertThat(created).isEqualTo(5012);
		final var request = ArgumentCaptor.forClass(CreateCalculationRequest.class);
		verify(lifecareIntegratorClientMock).createCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(SYSTEM_SENDER), request.capture());
		assertThat(request.getValue().getPartyId()).isEqualTo(PARTY_ID);
		assertThat(request.getValue().getNormId()).isEqualTo(7);
	}

	/**
	 * The integrator declares these non-nullable. Naming them beats a constraint violation from two hops away, and it
	 * has to happen before the call so an incomplete body never reaches Lifecare.
	 */
	@Test
	void createCalculationNamesTheRequiredFieldsTheBodyIsMissing() {

		assertThatThrownBy(() -> lifecareIntegratorIntegration.createCalculation(MUNICIPALITY_ID, ERRAND_ID, new PostCalculationBodyRequest().personId(PARTY_ID)))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasMessageContaining("normId")
			.hasMessageContaining("calculationDate")
			.hasMessageContaining("calculationFromDate")
			.hasMessageContaining("calculationToDate");

		verify(lifecareIntegratorClientMock, never()).createCalculation(any(), any(), any(), any());
	}

	/** An unparseable date is a missing date, reported by name rather than as a stack trace from the mapper. */
	@Test
	void createCalculationRejectsAnUnparseableDateByName() {

		assertThatThrownBy(() -> lifecareIntegratorIntegration.createCalculation(MUNICIPALITY_ID, ERRAND_ID, completeCalculationBody().calculationToDate("garbage")))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasMessageContaining("calculationToDate")
			.hasMessageNotContaining("normId");

		verify(lifecareIntegratorClientMock, never()).createCalculation(any(), any(), any(), any());
	}

	/** A create that answers without an id yields null rather than an exception; the caller decides what that means. */
	@Test
	void aCreateWithNoIdInTheResponseYieldsNull() {
		when(lifecareIntegratorClientMock.createCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(SYSTEM_SENDER), any())).thenReturn(new CreateResponse());

		assertThat(lifecareIntegratorIntegration.createCalculation(MUNICIPALITY_ID, ERRAND_ID, completeCalculationBody())).isNull();
	}

	/**
	 * The attachment is bound by actualisation id, so there is no person to resolve. FamilyCare's
	 * {@code documentSenderType} becomes the integrator's {@code senderType}, and the bytes are sent as a PDF part.
	 */
	@Test
	void postActualisationAttachmentUploadsThePdfWithoutResolvingAPerson() {
		final var content = "%PDF-1.7".getBytes(UTF_8);

		lifecareIntegratorIntegration.postActualisationAttachment(MUNICIPALITY_ID, ERRAND_ID, 88, new AttachmentUpload("Hyresavi", "Den enskilde", "Hyra juni", "Berit Berg", "hyra.pdf", content));

		final var file = ArgumentCaptor.forClass(MultipartFile.class);
		verify(lifecareIntegratorClientMock).addActualisationAttachment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(SYSTEM_SENDER), eq(88), eq("Hyresavi"), eq("Den enskilde"),
			eq("Hyra juni"), eq("Berit Berg"), file.capture());
		assertThat(file.getValue().getName()).isEqualTo("file");
		assertThat(file.getValue().getOriginalFilename()).isEqualTo("hyra.pdf");
		assertThat(file.getValue().getContentType()).isEqualTo(APPLICATION_PDF_VALUE);
		assertThatNoException().isThrownBy(() -> assertThat(file.getValue().getBytes()).isEqualTo(content));
	}

	@Test
	void anUploadFailureBecomesBadGateway() {
		doThrow(new IllegalStateException("connection reset")).when(lifecareIntegratorClientMock)
			.addActualisationAttachment(any(), any(), any(), any(), any(), any(), any(), any(), any());

		assertThatThrownBy(() -> lifecareIntegratorIntegration.postActualisationAttachment(MUNICIPALITY_ID, ERRAND_ID, 88, new AttachmentUpload("Hyresavi", "Den enskilde", null, null, "hyra.pdf", new byte[0])))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY)
			.hasMessageContaining("uploading an actualisation attachment")
			.hasMessageNotContaining("connection reset");
	}

	private static PostCalculationBodyRequest completeCalculationBody() {
		return new PostCalculationBodyRequest()
			.personId(PARTY_ID)
			.normId(7)
			.calculationDate("2026-06-01T00:00:00")
			.calculationFromDate("2026-06-01T00:00:00")
			.calculationToDate("2026-06-30T00:00:00");
	}

	// Reminders

	@Test
	void readRemindersReadsTheInsatsReminders() {
		final var reminders = List.of(new Reminder().id(40));
		when(lifecareIntegratorClientMock.getReminders(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53)).thenReturn(new RemindersResponse().reminders(reminders));

		assertThat(lifecareIntegratorIntegration.readReminders(OTHER_MUNICIPALITY_ID, ERRAND_ID, 53)).isEqualTo(reminders);
	}

	@Test
	void readRemindersIsEmptyWithoutAnAnswer() {
		when(lifecareIntegratorClientMock.getReminders(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53)).thenReturn(null);

		assertThat(lifecareIntegratorIntegration.readReminders(OTHER_MUNICIPALITY_ID, ERRAND_ID, 53)).isEmpty();
	}

	@Test
	void readReminderOptionsReadsTheInsatsOptions() {
		final var options = new ReminderOptions().defaultPriority(2);
		when(lifecareIntegratorClientMock.getReminderOptions(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53)).thenReturn(options);

		assertThat(lifecareIntegratorIntegration.readReminderOptions(OTHER_MUNICIPALITY_ID, ERRAND_ID, 53)).isEqualTo(options);
	}

	@Test
	void readReminderOptionsIsEmptyWithoutAnAnswer() {
		when(lifecareIntegratorClientMock.getReminderOptions(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53)).thenReturn(null);

		assertThat(lifecareIntegratorIntegration.readReminderOptions(OTHER_MUNICIPALITY_ID, ERRAND_ID, 53)).isEqualTo(new ReminderOptions());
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
	void readJobStimulusPeriodsIsEmptyWithoutAnAnswer() {
		when(lifecareIntegratorClientMock.getJobStimulusPeriods(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24)).thenReturn(null);

		assertThat(lifecareIntegratorIntegration.readJobStimulusPeriods(OTHER_MUNICIPALITY_ID, ERRAND_ID, 24)).isEmpty();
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
	void readDecisionTypesIsEmptyWithoutAnAnswer() {
		when(lifecareIntegratorClientMock.getDecisionTypes(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 22)).thenReturn(null);

		assertThat(lifecareIntegratorIntegration.readDecisionTypes(OTHER_MUNICIPALITY_ID, ERRAND_ID, 22)).isEmpty();
	}

	@Test
	void readDecisionReasonsReadsTheTypesReasonsWithoutAnErrand() {
		final var reasons = List.of(new DecisionReason().code(19));
		when(lifecareIntegratorClientMock.getDecisionTypeReasons(OTHER_MUNICIPALITY_ID, null, SYSTEM_SENDER, 153)).thenReturn(new DecisionReasonsResponse().reasons(reasons));

		assertThat(lifecareIntegratorIntegration.readDecisionReasons(OTHER_MUNICIPALITY_ID, 153)).isEqualTo(reasons);
	}

	@Test
	void readDecisionReasonsIsEmptyWithoutAnAnswer() {
		when(lifecareIntegratorClientMock.getDecisionTypeReasons(OTHER_MUNICIPALITY_ID, null, SYSTEM_SENDER, 153)).thenReturn(null);

		assertThat(lifecareIntegratorIntegration.readDecisionReasons(OTHER_MUNICIPALITY_ID, 153)).isEmpty();
	}

	@Test
	void readDecisionReadsTheSavedDecision() {
		final var answer = new SavedDecision().id(98);
		when(lifecareIntegratorClientMock.getSavedDecision(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 98)).thenReturn(answer);

		assertThat(lifecareIntegratorIntegration.readDecision(OTHER_MUNICIPALITY_ID, ERRAND_ID, 98)).isSameAs(answer);
	}

	@Test
	void readDecisionIsEmptyWithoutAnAnswer() {
		when(lifecareIntegratorClientMock.getSavedDecision(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 98)).thenReturn(null);

		assertThat(lifecareIntegratorIntegration.readDecision(OTHER_MUNICIPALITY_ID, ERRAND_ID, 98)).isEqualTo(new SavedDecision());
	}

	@Test
	void registerDecisionPostsTheRequestWithTheNormberakning() {
		final var body = new DecisionRequest().decisionTypeCode(153);
		final var answer = new CreateResponse().id(98);
		when(lifecareIntegratorClientMock.registerDecision(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 22, 25, body)).thenReturn(answer);

		assertThat(lifecareIntegratorIntegration.registerDecision(OTHER_MUNICIPALITY_ID, ERRAND_ID, 22, 25, body)).isSameAs(answer);
	}

	@Test
	void registerDecisionLeavesItsFailureToTheCaller() {
		final var body = new DecisionRequest().decisionTypeCode(153);
		final var failure = new IllegalStateException("Read timed out");
		when(lifecareIntegratorClientMock.registerDecision(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 22, null, body)).thenThrow(failure);

		assertThatThrownBy(() -> lifecareIntegratorIntegration.registerDecision(OTHER_MUNICIPALITY_ID, ERRAND_ID, 22, null, body)).isSameAs(failure);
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
	void readRegisteredPaymentsIsEmptyWithoutAnAnswer() {
		when(lifecareIntegratorClientMock.getRegisteredPayments(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24)).thenReturn(null);

		assertThat(lifecareIntegratorIntegration.readRegisteredPayments(OTHER_MUNICIPALITY_ID, ERRAND_ID, 24)).isEmpty();
	}

	@Test
	void registerPaymentPostsTheRequestOnTheInsats() {
		final var body = new RegisterPaymentRequest().amount(BigDecimal.ONE);
		final var answer = new CreateResponse().id(4);
		when(lifecareIntegratorClientMock.registerPayment(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24, body)).thenReturn(answer);

		assertThat(lifecareIntegratorIntegration.registerPayment(OTHER_MUNICIPALITY_ID, ERRAND_ID, 24, body)).isSameAs(answer);
	}

	@Test
	void readPaymentOptionsIsEmptyWithoutAnAnswer() {
		when(lifecareIntegratorClientMock.getPaymentOptions(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24)).thenReturn(null);

		assertThat(lifecareIntegratorIntegration.readPaymentOptions(OTHER_MUNICIPALITY_ID, ERRAND_ID, 24)).isEqualTo(new PaymentOptions());
	}

	@Test
	void registerPaymentLeavesItsFailureToTheCaller() {
		final var body = new RegisterPaymentRequest().amount(BigDecimal.ONE);
		final var open = CallNotPermittedException.createCallNotPermittedException(CircuitBreaker.ofDefaults("x"));
		when(lifecareIntegratorClientMock.registerPayment(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24, body)).thenThrow(open);

		assertThatThrownBy(() -> lifecareIntegratorIntegration.registerPayment(OTHER_MUNICIPALITY_ID, ERRAND_ID, 24, body)).isSameAs(open);
	}

	// Calculations

	@Test
	void readNormCalculationCatalogueReadsTheInsatsCatalogue() {
		final var answer = new NormCalculationCatalogue().norms(List.of(new NormCalculationCatalogueEntry().id(1)));
		when(lifecareIntegratorClientMock.getNormCalculationCatalogue(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24)).thenReturn(answer);

		assertThat(lifecareIntegratorIntegration.readNormCalculationCatalogue(OTHER_MUNICIPALITY_ID, ERRAND_ID, 24)).isSameAs(answer);
	}

	@Test
	void readNormCalculationCatalogueIsEmptyWithoutAnAnswer() {
		assertThat(lifecareIntegratorIntegration.readNormCalculationCatalogue(OTHER_MUNICIPALITY_ID, ERRAND_ID, 24).getNorms()).isEmpty();
	}

	@Test
	void createNormCalculationLeavesItsFailureToTheCaller() {
		final var body = new CreateNormCalculationRequest().normName("Riksnorm 2026");
		final var answer = new NormCalculation().calculationId(31);
		when(lifecareIntegratorClientMock.createNormCalculation(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24, body)).thenReturn(answer);

		assertThat(lifecareIntegratorIntegration.createNormCalculation(OTHER_MUNICIPALITY_ID, ERRAND_ID, 24, body)).isSameAs(answer);

		final var open = CallNotPermittedException.createCallNotPermittedException(CircuitBreaker.ofDefaults("x"));
		when(lifecareIntegratorClientMock.createNormCalculation(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 24, body)).thenThrow(open);
		assertThatThrownBy(() -> lifecareIntegratorIntegration.createNormCalculation(OTHER_MUNICIPALITY_ID, ERRAND_ID, 24, body)).isSameAs(open);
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
	void changeNormCalculationTurnsAFailedCallInto502() {
		final var change = new NormCalculationChange();
		when(lifecareIntegratorClientMock.changeNormCalculation(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 31, change)).thenThrow(new IllegalStateException("broken pipe"));

		assertThatThrownBy(() -> lifecareIntegratorIntegration.changeNormCalculation(OTHER_MUNICIPALITY_ID, ERRAND_ID, 31, change))
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY);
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
		lifecareIntegratorIntegration.deleteCalculation(ERRAND_ID, 31);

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

		assertThat(lifecareIntegratorIntegration.printDecision(ERRAND_ID, 98)).isEqualTo(decision);
		assertThat(lifecareIntegratorIntegration.printDocument(ERRAND_ID, 3)).isEqualTo(document);
		assertThat(lifecareIntegratorIntegration.printCalculation(ERRAND_ID, 31)).isEqualTo(calculation);
	}

	@Test
	void anAnswerThatIsNotAPdfIsABadGateway() {
		when(lifecareIntegratorClientMock.printDecision(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 98)).thenReturn("<html>".getBytes(StandardCharsets.UTF_8));

		assertThatThrownBy(() -> lifecareIntegratorIntegration.printDecision(ERRAND_ID, 98))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY);
				assertThat(problem.getDetail()).isEqualTo("Lifecare did not answer with a PDF");
			});
	}

	@Test
	void anEmptyPrintIsABadGateway() {
		when(lifecareIntegratorClientMock.printDocument(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 3)).thenReturn(null);
		when(lifecareIntegratorClientMock.printCalculation(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 31)).thenReturn("%PD".getBytes(StandardCharsets.UTF_8));

		assertThatThrownBy(() -> lifecareIntegratorIntegration.printDocument(ERRAND_ID, 3))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY));
		assertThatThrownBy(() -> lifecareIntegratorIntegration.printCalculation(ERRAND_ID, 31))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY));
	}

	@Test
	void aPrintFromAnIntegratorThatCannotBeReachedIsABadGateway() {
		when(lifecareIntegratorClientMock.printCalculation(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 31)).thenThrow(new IllegalStateException("connection reset"));

		assertThatThrownBy(() -> lifecareIntegratorIntegration.printCalculation(ERRAND_ID, 31))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY);
				assertThat(problem.getDetail()).isEqualTo("The call to lifecare-integrator failed (IllegalStateException)");
			});
	}

	@Test
	void aPrintTheIntegratorRefusesPassesItsProblemOn() {
		final var notFound = Problem.valueOf(NOT_FOUND, "Beslutet finns inte");
		when(lifecareIntegratorClientMock.printDecision(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 98)).thenThrow(notFound);

		assertThatThrownBy(() -> lifecareIntegratorIntegration.printDecision(ERRAND_ID, 98)).isSameAs(notFound);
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
	void aNotFoundFromTheIntegratorPassesUnchanged() {
		final var notFound = Problem.valueOf(NOT_FOUND, "Bevakningen finns inte");
		doThrow(notFound).when(lifecareIntegratorClientMock).removeReminder(OTHER_MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53, 40);

		assertThatThrownBy(() -> lifecareIntegratorIntegration.removeReminder(OTHER_MUNICIPALITY_ID, ERRAND_ID, 53, 40)).isSameAs(notFound);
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
	void anOpenCircuitIsABadGateway() {
		when(lifecareIntegratorClientMock.getLatestNormCalculations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53))
			.thenThrow(CallNotPermittedException.createCallNotPermittedException(CircuitBreaker.ofDefaults("x")));

		assertThatThrownBy(() -> lifecareIntegratorIntegration.readLatestNormCalculations(MUNICIPALITY_ID, ERRAND_ID, 53))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getDetail()).isEqualTo("The call to lifecare-integrator failed (CallNotPermittedException)"));
	}

	@Test
	void anAnswerWithoutABodyIsAnEmptyList() {
		when(lifecareIntegratorClientMock.getLatestNormCalculations(MUNICIPALITY_ID, ERRAND_ID, SYSTEM_SENDER, 53)).thenReturn(null);

		assertThat(lifecareIntegratorIntegration.readLatestNormCalculations(MUNICIPALITY_ID, ERRAND_ID, 53)).isEmpty();
	}
}
