package apptest;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;
import se.sundsvall.caremanagement.Application;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;
import se.sundsvall.dept44.test.AbstractAppTest;
import se.sundsvall.dept44.test.annotation.wiremock.WireMockAppTestSuite;

import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.patchRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.LOCATION;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;

@WireMockAppTestSuite(files = "classpath:/LifecareIntegratorIT/", classes = Application.class)
@Sql({
	"/db/scripts/truncate.sql",
	"/db/scripts/testdata-it.sql",
	"/db/scripts/testdata-lifecare-calculation-it.sql",
	"/db/scripts/testdata-lifecare-integrator-it.sql"
})
class LifecareIntegratorIT extends AbstractAppTest {

	private static final String ERRAND_ID = "77777777-7777-7777-7777-777777777777";
	private static final String ERRAND_WITHOUT_DECISION_ID = "88888888-8888-8888-8888-888888888888";
	private static final String ERRAND_WITH_CALCULATION_ID = "99999999-9999-9999-9999-999999999999";
	private static final String PATH = "/2281/MY_NAMESPACE/errands/financial-assistance";
	private static final String SENT_BY = "X-Sent-By";
	private static final String CASEWORKER = "joe01doe; type=adAccount";
	private static final String APPLICANT_RECORDS = "/api-lifecare-integrator/2281/family-care/persons/aaaaaaaa-0000-4000-8000-000000000001/records";
	private static final String REQUEST_FILE = "request.json";
	private static final String RESPONSE_FILE = "response.json";

	@Autowired
	private FinancialAssistanceRepository financialAssistanceRepository;

	@Test
	void test01_decisionReasonsAreReadThroughTheIntegrator() {
		setupCall()
			.withServicePath(PATH + "/lifecare/decision-types/153/reasons")
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test02_decisionPdfIsPrintedThroughTheIntegrator() throws IOException {
		setupCall()
			.withServicePath(PATH + "/" + ERRAND_ID + "/lifecare/decision/pdf")
			.withHttpMethod(GET)
			.withHeader(SENT_BY, CASEWORKER)
			.withExpectedResponseStatus(OK)
			.withExpectedBinaryResponse("decision.pdf")
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test03_paymentIsRegisteredThroughTheIntegrator() {
		// The stub matches the request the form's values become.
		setupCall()
			.withServicePath(PATH + "/" + ERRAND_ID + "/lifecare/payments")
			.withHttpMethod(POST)
			.withHeader(SENT_BY, CASEWORKER)
			.withRequest(REQUEST_FILE)
			.withExpectedResponseStatus(CREATED)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequest();

		wiremock.verify(1, postRequestedFor(urlPathEqualTo("/api-lifecare-integrator/2281/family-care/services/7700/payments")));
		verifyStubs();

		assertThat(financialAssistanceRepository.findWithLifecarePaymentIdsByErrandId(ERRAND_ID))
			.map(FinancialAssistanceEntity::getLifecarePaymentIds)
			.hasValueSatisfying(paymentIds -> assertThat(paymentIds).containsExactly("4242"));
	}

	@Test
	void test04_aDecisionIsCreatedThroughTheIntegrator() {
		// The create stub matches the caseworker's beslut as the integrator takes it.
		setupCall()
			.withServicePath(PATH + "/" + ERRAND_WITHOUT_DECISION_ID + "/lifecare/decision")
			.withHttpMethod(PUT)
			.withHeader(SENT_BY, CASEWORKER)
			.withRequest(REQUEST_FILE)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequest();

		wiremock.verify(1, postRequestedFor(urlPathEqualTo("/api-lifecare-integrator/2281/family-care/services/8800/decisions")));
		verifyStubs();

		assertThat(financialAssistanceRepository.findByErrandId(ERRAND_WITHOUT_DECISION_ID))
			.hasValueSatisfying(entity -> assertThat(entity.getLifecareDecisionId()).isEqualTo(9900));
	}

	@Test
	void test05_documentsAreListedByTheApplicantsPartyId() {
		setupCall()
			.withServicePath(PATH + "/" + ERRAND_ID + "/lifecare/documents")
			.withHttpMethod(GET)
			.withHeader(SENT_BY, CASEWORKER)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequest();

		wiremock.verify(1, getRequestedFor(urlPathEqualTo(APPLICANT_RECORDS)));
		wiremock.verify(0, anyRequestedFor(urlPathMatching("/api-citizen/.*")));
	}

	@Test
	void test06_paymentOptionsAreReadThroughTheIntegrator() {
		setupCall()
			.withServicePath(PATH + "/" + ERRAND_ID + "/lifecare/payment-options")
			.withHttpMethod(GET)
			.withHeader(SENT_BY, CASEWORKER)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequest();
	}

	@Test
	void test07_registeredPaymentsAreReadThroughTheIntegrator() {
		setupCall()
			.withServicePath(PATH + "/" + ERRAND_ID + "/lifecare/payments")
			.withHttpMethod(GET)
			.withHeader(SENT_BY, CASEWORKER)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequest();
	}

	@Test
	void test08_aNormberakningIsCreatedThroughTheIntegrator() {
		// The create stub matches careM's draft as the integrator takes it.
		setupCall()
			.withServicePath(PATH + "/" + ERRAND_WITHOUT_DECISION_ID + "/lifecare/calculation")
			.withHttpMethod(POST)
			.withHeader(SENT_BY, CASEWORKER)
			.withRequest(REQUEST_FILE)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequest();

		wiremock.verify(1, postRequestedFor(urlPathEqualTo("/api-lifecare-integrator/2281/family-care/services/8800/norm-calculations")));
		verifyStubs();

		assertThat(financialAssistanceRepository.findByErrandId(ERRAND_WITHOUT_DECISION_ID))
			.hasValueSatisfying(entity -> assertThat(entity.getLifecareCalculationId()).isEqualTo(9930));
	}

	@Test
	void test09_aNormberakningRowIsChangedThroughTheIntegrator() {
		setupCall()
			.withServicePath(PATH + "/" + ERRAND_WITH_CALCULATION_ID + "/lifecare/normberakning/incomes/1")
			.withHttpMethod(PATCH)
			.withHeader(SENT_BY, CASEWORKER)
			.withRequest(REQUEST_FILE)
			.withExpectedResponseStatus(NO_CONTENT)
			.sendRequest();

		wiremock.verify(1, patchRequestedFor(urlPathEqualTo("/api-lifecare-integrator/2281/family-care/norm-calculations/9930")));
		verifyStubs();
	}

	@Test
	void test10_aJobStimulusPeriodIsAddedThroughTheIntegrator() {
		setupCall()
			.withServicePath(PATH + "/" + ERRAND_ID + "/lifecare/job-stimulus-periods")
			.withHttpMethod(POST)
			.withHeader(SENT_BY, CASEWORKER)
			.withRequest(REQUEST_FILE)
			.withExpectedResponseStatus(CREATED)
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test11_aReminderIsCreatedThroughTheIntegrator() {
		setupCall()
			.withServicePath(PATH + "/" + ERRAND_ID + "/lifecare/reminders")
			.withHttpMethod(POST)
			.withHeader(SENT_BY, CASEWORKER)
			.withRequest(REQUEST_FILE)
			.withExpectedResponseStatus(CREATED)
			.sendRequest();

		wiremock.verify(1, postRequestedFor(urlPathEqualTo("/api-lifecare-integrator/2281/family-care/services/7700/reminders")));
		verifyStubs();
	}

	@Test
	void test12_aJournalNoteIsCreatedThroughTheIntegrator() {
		setupCall()
			.withServicePath(PATH + "/" + ERRAND_ID + "/lifecare/documents/journal-notes")
			.withHttpMethod(POST)
			.withHeader(SENT_BY, CASEWORKER)
			.withRequest(REQUEST_FILE)
			.withExpectedResponseStatus(CREATED)
			.withExpectedResponseHeader(LOCATION, List.of("^/2281/MY_NAMESPACE/errands/financial-assistance/" + ERRAND_ID + "/lifecare/documents/journal-notes/138$"))
			.withExpectedResponse(RESPONSE_FILE)
			.sendRequest();

		wiremock.verify(1, postRequestedFor(urlPathEqualTo("/api-lifecare-integrator/2281/family-care/services/7700/journal-notes")));
		verifyStubs();
	}
}
