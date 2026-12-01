package se.sundsvall.caremanagement.process.api;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import se.sundsvall.caremanagement.Application;
import se.sundsvall.caremanagement.process.api.model.ErrandProcess;
import se.sundsvall.caremanagement.process.api.model.ErrandProcessReport;
import se.sundsvall.caremanagement.process.api.model.ProcessActivity;
import se.sundsvall.caremanagement.process.api.model.ProcessSignalRequest;
import se.sundsvall.caremanagement.process.service.ErrandProcessResult;
import se.sundsvall.caremanagement.process.service.ErrandProcessService;
import se.sundsvall.caremanagement.process.service.ProcessSignalService;
import se.sundsvall.dept44.support.Identifier;

import static java.util.UUID.randomUUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;
import static org.springframework.data.domain.Sort.Direction.DESC;
import static org.springframework.http.HttpHeaders.LOCATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@SpringBootTest(classes = Application.class, webEnvironment = RANDOM_PORT)
@AutoConfigureWebTestClient
@ActiveProfiles("junit")
class ErrandProcessResourceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "my-namespace";
	private static final String ERRAND_ID = randomUUID().toString();
	private static final String INSTANCE_ID = "8f1c2b6e-1f4a-4d61-9a0e-2b7c1f0a5e33";
	private static final String BASE_PATH = "/{municipalityId}/{namespace}/errands/{errandId}";
	private static final Map<String, String> PATH_VARIABLES = Map.of("municipalityId", MUNICIPALITY_ID, "namespace", NAMESPACE, "errandId", ERRAND_ID, "processInstanceId", INSTANCE_ID);

	@Autowired
	private WebTestClient webTestClient;

	@MockitoBean
	private ErrandProcessService processServiceMock;

	@MockitoBean
	private ProcessSignalService signalServiceMock;

	private static ErrandProcessReport report() {
		return ErrandProcessReport.create()
			.withProcessService("pw-drakel")
			.withProcessKey("rakel-ekonomiskt-bistand")
			.withProcessStatus("WAITING");
	}

	@Test
	void firstReportIsCreatedWithALocation() {
		final var process = ErrandProcess.create().withId("row-1").withProcessInstanceId(INSTANCE_ID).withProcessStatus("WAITING");
		when(processServiceMock.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report())).thenReturn(new ErrandProcessResult(process, true));

		final var response = webTestClient.put()
			.uri(uri -> uri.path(BASE_PATH + "/processes/{processInstanceId}").build(PATH_VARIABLES))
			.header(Identifier.HEADER_NAME, "pw-drakel; type=processEngine")
			.contentType(APPLICATION_JSON)
			.bodyValue(report())
			.exchange()
			.expectStatus().isCreated()
			.expectHeader().location("/" + MUNICIPALITY_ID + "/" + NAMESPACE + "/errands/" + ERRAND_ID + "/processes/" + INSTANCE_ID)
			.expectBody(ErrandProcess.class)
			.returnResult()
			.getResponseBody();

		assertThat(response).isEqualTo(process);
		verifyNoInteractions(signalServiceMock);
	}

	@Test
	void laterReportIsOk() {
		final var process = ErrandProcess.create().withId("row-1").withProcessInstanceId(INSTANCE_ID).withProcessStatus("RUNNING");
		when(processServiceMock.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report())).thenReturn(new ErrandProcessResult(process, false));

		final var response = webTestClient.put()
			.uri(uri -> uri.path(BASE_PATH + "/processes/{processInstanceId}").build(PATH_VARIABLES))
			.header(Identifier.HEADER_NAME, "pw-drakel; type=processEngine")
			.contentType(APPLICATION_JSON)
			.bodyValue(report())
			.exchange()
			.expectStatus().isOk()
			.expectHeader().doesNotExist(LOCATION)
			.expectBody(ErrandProcess.class)
			.returnResult()
			.getResponseBody();

		assertThat(response).isEqualTo(process);
	}

	@Test
	void readProcesses() {
		final var processes = List.of(ErrandProcess.create().withId("row-1"), ErrandProcess.create().withId("row-2"));
		when(processServiceMock.readProcesses(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(processes);

		final var response = webTestClient.get()
			.uri(uri -> uri.path(BASE_PATH + "/processes").build(PATH_VARIABLES))
			.header(Identifier.HEADER_NAME, "joe01doe; type=adAccount")
			.exchange()
			.expectStatus().isOk()
			.expectBodyList(ErrandProcess.class)
			.returnResult()
			.getResponseBody();

		assertThat(response).isEqualTo(processes);
	}

	@Test
	void readProcessActivitiesWithTheDefaultPage() {
		final var expectedPageable = PageRequest.of(0, 50, DESC, "occurredAt");
		when(processServiceMock.readProcessActivities(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(ERRAND_ID), isNull(), any(Pageable.class)))
			.thenReturn(new PageImpl<>(List.of(ProcessActivity.create().withId("activity-1")), expectedPageable, 1));

		webTestClient.get()
			.uri(uri -> uri.path(BASE_PATH + "/process-activities").build(PATH_VARIABLES))
			.header(Identifier.HEADER_NAME, "joe01doe; type=adAccount")
			.exchange()
			.expectStatus().isOk()
			.expectBody()
			.jsonPath("$.content[0].id").isEqualTo("activity-1");

		verify(processServiceMock).readProcessActivities(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, null, expectedPageable);
	}

	@Test
	void readProcessActivitiesOfOneInstance() {
		final var expectedPageable = PageRequest.of(1, 10, DESC, "created");
		when(processServiceMock.readProcessActivities(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(ERRAND_ID), eq(INSTANCE_ID), any(Pageable.class)))
			.thenReturn(new PageImpl<>(List.of(), expectedPageable, 0));

		webTestClient.get()
			.uri(uri -> uri.path(BASE_PATH + "/process-activities")
				.queryParam("processInstanceId", INSTANCE_ID)
				.queryParam("page", 1)
				.queryParam("size", 10)
				.queryParam("sort", "created,desc")
				.build(PATH_VARIABLES))
			.header(Identifier.HEADER_NAME, "joe01doe; type=adAccount")
			.exchange()
			.expectStatus().isOk();

		verify(processServiceMock).readProcessActivities(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, expectedPageable);
	}

	@Test
	void signalProcess() {
		webTestClient.post()
			.uri(uri -> uri.path(BASE_PATH + "/processes/{processInstanceId}/signals").build(PATH_VARIABLES))
			.header(Identifier.HEADER_NAME, "joe01doe; type=adAccount")
			.contentType(APPLICATION_JSON)
			.bodyValue(ProcessSignalRequest.create().withSignal("approve"))
			.exchange()
			.expectStatus().isAccepted()
			.expectBody().isEmpty();

		verify(signalServiceMock).signalProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, "approve");
		verifyNoInteractions(processServiceMock);
	}
}
