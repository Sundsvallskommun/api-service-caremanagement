package se.sundsvall.caremanagement.process.api;

import java.util.List;
import java.util.Map;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.caremanagement.Application;
import se.sundsvall.caremanagement.process.api.model.ErrandProcessReport;
import se.sundsvall.caremanagement.process.api.model.ProcessActivity;
import se.sundsvall.caremanagement.process.api.model.ProcessError;
import se.sundsvall.caremanagement.process.service.ErrandProcessService;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.dept44.problem.violations.Violation;
import se.sundsvall.dept44.support.Identifier;

import static java.util.UUID.randomUUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@SpringBootTest(classes = Application.class, webEnvironment = RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("junit")
class ErrandProcessResourceFailureTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "my-namespace";
	private static final String ERRAND_ID = randomUUID().toString();
	private static final String INSTANCE_ID = "8f1c2b6e-1f4a-4d61-9a0e-2b7c1f0a5e33";
	private static final String REPORT_PATH = "/{municipalityId}/{namespace}/errands/{errandId}/processes/{processInstanceId}";
	private static final String ONE_OF_STATUSES = "must be one of: [RUNNING, WAITING, RETRYING, COMPLETED, FAILED]";

	@Autowired
	private WebTestClient webTestClient;

	@MockitoBean
	private ErrandProcessService processServiceMock;

	private static ErrandProcessReport report() {
		return ErrandProcessReport.create()
			.withProcessService("pw-drakel")
			.withProcessKey("rakel-ekonomiskt-bistand-ateransokan")
			.withProcessStatus("WAITING");
	}

	private static void assertConstraintViolation(final ConstraintViolationProblem response, final Tuple... violations) {
		assertThat(response).isNotNull();
		assertThat(response.getTitle()).isEqualTo("Constraint Violation");
		assertThat(response.getStatus()).isEqualTo(BAD_REQUEST);
		assertThat(response.getViolations())
			.extracting(Violation::field, Violation::message)
			.containsExactlyInAnyOrder(violations);
	}

	private ConstraintViolationProblem putReport(final String municipalityId, final String errandId, final String processInstanceId, final ErrandProcessReport report) {
		return webTestClient.put()
			.uri(uri -> uri.path(REPORT_PATH).build(Map.of("municipalityId", municipalityId, "namespace", NAMESPACE, "errandId", errandId, "processInstanceId", processInstanceId)))
			.header(Identifier.HEADER_NAME, "pw-drakel; type=processEngine")
			.contentType(APPLICATION_JSON)
			.bodyValue(report)
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();
	}

	@Test
	void retryWithInvalidPath() {
		final var response = webTestClient.post()
			.uri(uri -> uri.path("/{municipalityId}/{namespace}/errands/{errandId}/processes/retry").build(Map.of("municipalityId", "x", "namespace", NAMESPACE, "errandId",
				"not-a-uuid")))
			.header(Identifier.HEADER_NAME, "joe01doe; type=adAccount")
			.exchange()
			.expectStatus().isBadRequest()
			.expectBody(ConstraintViolationProblem.class)
			.returnResult()
			.getResponseBody();

		assertConstraintViolation(response,
			tuple("retryProcess.municipalityId", "not a valid municipality ID"),
			tuple("retryProcess.errandId", "not a valid UUID"));
		verifyNoInteractions(processServiceMock);
	}

	@Test
	void reportWithInvalidPath() {
		assertConstraintViolation(putReport("x", "not-a-uuid", "a".repeat(65), report()),
			tuple("reportProcess.municipalityId", "not a valid municipality ID"),
			tuple("reportProcess.errandId", "not a valid UUID"),
			tuple("reportProcess.processInstanceId", "size must be between 0 and 64"));
		verifyNoInteractions(processServiceMock);
	}

	@Test
	void reportWithEmptyBody() {
		assertConstraintViolation(putReport(MUNICIPALITY_ID, ERRAND_ID, INSTANCE_ID, ErrandProcessReport.create()),
			tuple("processService", "must not be blank"),
			tuple("processKey", "must not be blank"),
			tuple("processStatus", ONE_OF_STATUSES));
		verifyNoInteractions(processServiceMock);
	}

	@Test
	void reportWithInvalidFields() {
		final var report = report()
			.withProcessStatus("DONE")
			.withProcessInstanceId("has blank")
			.withError(ProcessError.create().withMessage("m".repeat(2049)))
			.withActivities(List.of(ProcessActivity.create().withSeverity("FATAL")));

		assertConstraintViolation(putReport(MUNICIPALITY_ID, ERRAND_ID, INSTANCE_ID, report),
			tuple("processStatus", ONE_OF_STATUSES),
			tuple("processInstanceId", "must be an id, without blanks"),
			tuple("error.message", "size must be between 0 and 2048"),
			tuple("activities[0].activityType", "must not be blank"),
			tuple("activities[0].severity", "must be one of: [INFO, WARN, ERROR]"),
			tuple("activities[0].occurredAt", "must not be null"));
		verifyNoInteractions(processServiceMock);
	}
}
