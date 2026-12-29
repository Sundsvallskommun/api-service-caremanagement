package apptest;

import java.io.FileNotFoundException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.jdbc.Sql;
import se.sundsvall.caremanagement.Application;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.dept44.test.AbstractAppTest;
import se.sundsvall.dept44.test.annotation.wiremock.WireMockAppTestSuite;

import static net.javacrumbs.jsonunit.core.Option.IGNORING_EXTRA_FIELDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.MediaType.MULTIPART_FORM_DATA;

@WireMockAppTestSuite(files = "classpath:/FinancialAssistanceActualisationIT/", classes = Application.class)
@Sql({
	"/db/scripts/truncate.sql",
	"/db/scripts/testdata-it.sql"
})
class FinancialAssistanceActualisationIT extends AbstractAppTest {

	private static final String ERRAND_ID = "44444444-4444-4444-4444-444444444444";
	private static final String ERRAND_PATH = "/2281/MY_NAMESPACE/errands/" + ERRAND_ID;
	private static final String SENT_BY = "X-Sent-By";
	private static final String PROCESS_ENGINE = "pw-drakel; type=processEngine";

	@Autowired
	private FinancialAssistanceRepository financialAssistanceRepository;

	@Test
	void test01_writeBackActualisation() {
		setupCall()
			.withServicePath("/2281/MY_NAMESPACE/errands/financial-assistance/" + ERRAND_ID + "/actualisation")
			.withHttpMethod(PUT)
			.withHeader(SENT_BY, PROCESS_ENGINE)
			.withRequest("request.json")
			.withExpectedResponseStatus(NO_CONTENT)
			.sendRequest();

		setupCall()
			.withServicePath(ERRAND_PATH + "/decisions")
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse("response-decisions.json")
			.withJsonAssertOptions(List.of(IGNORING_EXTRA_FIELDS))
			.sendRequestAndVerifyResponse();

		setupCall()
			.withServicePath(ERRAND_PATH)
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse("response-errand.json")
			.withJsonAssertOptions(List.of(IGNORING_EXTRA_FIELDS))
			.sendRequestAndVerifyResponse();

		assertThat(financialAssistanceRepository.findByErrandId(ERRAND_ID))
			.hasValueSatisfying(application -> assertThat(application.getLifecareServiceId()).isEqualTo(7700));
	}

	@Test
	void test02_aDocumentIsArchivedToTheApplicantsActualisation() throws FileNotFoundException {
		setupCall()
			.withServicePath("/2281/MY_NAMESPACE/errands/financial-assistance/actualisations/5012/archive?partyId=aaaaaaaa-0000-4000-8000-000000000001")
			.withHttpMethod(POST)
			.withContentType(MULTIPART_FORM_DATA)
			.withRequestFile("file", "tillagg.pdf")
			.withExpectedResponseStatus(NO_CONTENT)
			.sendRequestAndVerifyResponse();
	}
}
