package apptest;

import java.time.OffsetDateTime;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.jdbc.Sql;
import se.sundsvall.caremanagement.Application;
import se.sundsvall.caremanagement.process.integration.db.ProcessEventOutboxRepository;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessEventOutboxEntity;
import se.sundsvall.caremanagement.process.service.scheduler.ProcessEventRelay;
import se.sundsvall.dept44.test.AbstractAppTest;
import se.sundsvall.dept44.test.annotation.wiremock.WireMockAppTestSuite;

import static net.javacrumbs.jsonunit.core.Option.IGNORING_EXTRA_FIELDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.http.HttpHeaders.LOCATION;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.http.HttpStatus.ACCEPTED;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.OK;

/**
 * The process events careM hands pw-drakel through the outbox, and the process reports pw-drakel sends back. The relay
 * is run directly, since its cron is off in the it profile.
 */
@WireMockAppTestSuite(files = "classpath:/ProcessEventIT/", classes = Application.class)
@Sql({
	"/db/scripts/truncate.sql",
	"/db/scripts/testdata-it.sql",
	"/db/scripts/testdata-withdrawal-it.sql"
})
class ProcessEventIT extends AbstractAppTest {

	private static final String REQUEST_FILE = "request.json";
	private static final String RESPONSE_FILE = "response.json";
	private static final String ERRAND_ID = "11111111-1111-1111-1111-111111111111";
	private static final String WITHDRAWAL_ERRAND_ID = "77777777-7777-7777-7777-777777777777";
	private static final String PROCESS_INSTANCE_ID = "8f1c2b6e-1f4a-4d61-9a0e-2b7c1f0a5e33";
	private static final String ERRAND_PATH = "/2281/MY_NAMESPACE/errands/" + ERRAND_ID;
	private static final String PROCESS_PATH = ERRAND_PATH + "/processes/" + PROCESS_INSTANCE_ID;
	private static final String SENT_BY = "X-Sent-By";
	private static final String PROCESS_ENGINE = "pw-drakel; type=processEngine";
	private static final String CASEWORKER = "joe01doe; type=adAccount";

	@Autowired
	private ProcessEventOutboxRepository outboxRepository;

	@Autowired
	private ProcessEventRelay relay;

	@Autowired
	private DataSource dataSource;

	@Test
	void test01_withdrawalReachesPwDrakel() {
		setupCall()
			.withServicePath("/2281/MY_NAMESPACE/errands/" + WITHDRAWAL_ERRAND_ID)
			.withHttpMethod(PATCH)
			.withRequest(REQUEST_FILE)
			.withExpectedResponseStatus(NO_CONTENT)
			.sendRequest()
			.andVerifyThat(() -> outboxRepository.count() == 1);

		relayWaitingRows();

		verifyStubs();
		assertThat(outboxRepository.findAll()).singleElement().satisfies(row -> assertThat(row.getDeliveredAt()).isNotNull());
	}

	@Test
	void test02_processReportIsStoredAndRead() {
		setupCall()
			.withServicePath(PROCESS_PATH)
			.withHttpMethod(PUT)
			.withHeader(SENT_BY, PROCESS_ENGINE)
			.withRequest(REQUEST_FILE)
			.withExpectedResponseStatus(CREATED)
			.withExpectedResponseHeader(LOCATION, List.of(PROCESS_PATH))
			.withExpectedResponse(RESPONSE_FILE)
			.withJsonAssertOptions(List.of(IGNORING_EXTRA_FIELDS))
			.sendRequestAndVerifyResponse();

		setupCall()
			.withServicePath(PROCESS_PATH)
			.withHttpMethod(PUT)
			.withHeader(SENT_BY, PROCESS_ENGINE)
			.withRequest("request-running.json")
			.withExpectedResponseStatus(OK)
			.withExpectedResponse("response-running.json")
			.withJsonAssertOptions(List.of(IGNORING_EXTRA_FIELDS))
			.sendRequestAndVerifyResponse();

		setupCall()
			.withServicePath(ERRAND_PATH + "/processes")
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse("response-processes.json")
			.withJsonAssertOptions(List.of(IGNORING_EXTRA_FIELDS))
			.sendRequestAndVerifyResponse();

		setupCall()
			.withServicePath(ERRAND_PATH)
			.withHttpMethod(GET)
			.withExpectedResponseStatus(OK)
			.withExpectedResponse("response-errand.json")
			.withJsonAssertOptions(List.of(IGNORING_EXTRA_FIELDS))
			.sendRequestAndVerifyResponse();
	}

	@Test
	void test03_signalReachesPwDrakel() {
		setupCall()
			.withServicePath(PROCESS_PATH)
			.withHttpMethod(PUT)
			.withHeader(SENT_BY, PROCESS_ENGINE)
			.withRequest(REQUEST_FILE)
			.withExpectedResponseStatus(CREATED)
			.sendRequest();

		setupCall()
			.withServicePath(PROCESS_PATH + "/signals")
			.withHttpMethod(POST)
			.withHeader(SENT_BY, CASEWORKER)
			.withRequest("request-signal.json")
			.withExpectedResponseStatus(ACCEPTED)
			.withExpectedResponseBodyIsNull()
			.sendRequest();

		relayWaitingRows();

		verifyStubs();
		assertThat(outboxRepository.findAll()).singleElement().satisfies(row -> assertThat(row.getDeliveredAt()).isNotNull());
	}

	@Test
	void test04_queuedProcessMessagesMoveToTheOutbox() {
		final var jdbcTemplate = new JdbcTemplate(dataSource);
		jdbcTemplate.execute("""
			CREATE TABLE process_message_retry (
			  id varchar(36) NOT NULL,
			  errand_id varchar(36) NOT NULL,
			  municipality_id varchar(8) NOT NULL,
			  namespace varchar(32) NOT NULL,
			  message_name varchar(64) NOT NULL,
			  variables varchar(1024) DEFAULT NULL,
			  status varchar(16) NOT NULL,
			  attempts int NOT NULL,
			  last_error varchar(1024) DEFAULT NULL,
			  next_attempt datetime(6) NOT NULL,
			  created datetime(6) NOT NULL,
			  PRIMARY KEY (id))""");
		jdbcTemplate.execute("""
			INSERT INTO process_message_retry (id, errand_id, municipality_id, namespace, message_name, variables, status, attempts, next_attempt, created) VALUES
			  ('r1', '%1$s', '2281', 'MY_NAMESPACE', 'PaymentDecisionReceived', '{"paymentDecision":"APPROVED"}', 'PENDING', 1, '2026-11-30 10:00:00', '2026-11-30 10:00:00'),
			  ('r2', '%1$s', '2281', 'MY_NAMESPACE', 'ErrandWithdrawn', '{}', 'PENDING', 1, '2026-11-30 10:00:00', '2026-11-30 10:01:00'),
			  ('r3', '%1$s', '2281', 'MY_NAMESPACE', 'KompletteringInkommen', '{}', 'PENDING', 1, '2026-11-30 10:00:00', '2026-11-30 10:02:00')""".formatted(ERRAND_ID));

		new ResourceDatabasePopulator(new ClassPathResource("db/migration/V1_39__move_process_message_retry_to_outbox.sql")).execute(dataSource);

		assertThat(outboxRepository.findAll())
			.extracting(ProcessEventOutboxEntity::getErrandId, ProcessEventOutboxEntity::getEventType, ProcessEventOutboxEntity::getEventSubType,
				ProcessEventOutboxEntity::getDecision, ProcessEventOutboxEntity::getSignalName, ProcessEventOutboxEntity::getStartAllowed, ProcessEventOutboxEntity::getDeliveredAt)
			.containsExactlyInAnyOrder(
				tuple(ERRAND_ID, "UPDATE", "DECISION", "APPROVED", null, false, null),
				tuple(ERRAND_ID, "UPDATE", "WITHDRAWN", null, null, false, null),
				tuple(ERRAND_ID, "UPDATE", "SIGNAL", null, "KompletteringInkommen", false, null));
	}

	/** The relay leaves rows younger than its transaction buffer alone, so the rows are made older first. */
	private void relayWaitingRows() {
		outboxRepository.findAll().forEach(row -> outboxRepository.save(row.withCreated(OffsetDateTime.now().minusMinutes(1))));
		relay.relay();
	}
}
