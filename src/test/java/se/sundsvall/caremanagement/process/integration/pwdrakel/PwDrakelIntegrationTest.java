package se.sundsvall.caremanagement.process.integration.pwdrakel;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import generated.se.sundsvall.pwdrakel.ErrandEvent;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import se.sundsvall.dept44.exception.ClientProblem;
import se.sundsvall.dept44.exception.ServerProblem;
import se.sundsvall.dept44.problem.Problem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.CONFLICT;

@ExtendWith(MockitoExtension.class)
class PwDrakelIntegrationTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String REFUSAL = "decision is required";

	private final ErrandEvent errandEvent = new ErrandEvent().eventId("event-1").errandId("errand-1").eventSubType("DECISION");

	private final ListAppender<ILoggingEvent> logAppender = new ListAppender<>();

	@Mock
	private PwDrakelClient clientMock;

	@InjectMocks
	private PwDrakelIntegration integration;

	private static Stream<RuntimeException> failuresWorthTryingAgain() {
		return Stream.of(
			new ServerProblem(BAD_GATEWAY, "pw-drakel error: {status=503 Service Unavailable}"),
			new ClientProblem(BAD_GATEWAY, "pw-drakel error: {status=401 Unauthorized}"),
			Problem.valueOf(BAD_GATEWAY, "pw-drakel error: {status=500 Internal Server Error}"),
			new IllegalStateException("Read timed out"));
	}

	@BeforeEach
	void setUp() {
		logAppender.start();
		logger().addAppender(logAppender);
	}

	@AfterEach
	void tearDown() {
		logger().detachAppender(logAppender);
	}

	@Test
	void sendErrandEventAccepted() {
		when(clientMock.handleErrandEvent(MUNICIPALITY_ID, NAMESPACE, errandEvent)).thenReturn(ResponseEntity.accepted().build());

		integration.sendErrandEvent(MUNICIPALITY_ID, NAMESPACE, errandEvent);

		verify(clientMock).handleErrandEvent(MUNICIPALITY_ID, NAMESPACE, errandEvent);
		assertThat(logAppender.list).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(ints = {
		400, 422
	})
	void sendErrandEventRefusedForGood(final int status) {
		when(clientMock.handleErrandEvent(MUNICIPALITY_ID, NAMESPACE, errandEvent)).thenThrow(new ClientProblem(HttpStatus.valueOf(status), REFUSAL));

		assertThatNoException().isThrownBy(() -> integration.sendErrandEvent(MUNICIPALITY_ID, NAMESPACE, errandEvent));
		assertThat(logAppender.list)
			.singleElement()
			.satisfies(event -> {
				assertThat(event.getLevel()).isEqualTo(Level.ERROR);
				assertThat(event.getFormattedMessage()).contains("DECISION", "event-1", "errand-1", String.valueOf(status), REFUSAL);
			});
	}

	@ParameterizedTest
	@MethodSource("failuresWorthTryingAgain")
	void sendErrandEventWorthTryingAgain(final RuntimeException failure) {
		when(clientMock.handleErrandEvent(MUNICIPALITY_ID, NAMESPACE, errandEvent)).thenThrow(failure);

		assertThatExceptionOfType(PwDrakelUnavailableException.class)
			.isThrownBy(() -> integration.sendErrandEvent(MUNICIPALITY_ID, NAMESPACE, errandEvent))
			.satisfies(exception -> {
				assertThat(exception.isCircuitOpen()).isFalse();
				assertThat(exception.isConflict()).isFalse();
				assertThat(exception.getCause()).isSameAs(failure);
				assertThat(exception.getMessage()).isEqualTo("pw-drakel did not take the event: " + failure.getMessage());
			});
	}

	@Test
	void sendErrandEventConflict() {
		final var conflict = new ClientProblem(CONFLICT, "no step waits for the event");
		when(clientMock.handleErrandEvent(MUNICIPALITY_ID, NAMESPACE, errandEvent)).thenThrow(conflict);

		assertThatExceptionOfType(PwDrakelUnavailableException.class)
			.isThrownBy(() -> integration.sendErrandEvent(MUNICIPALITY_ID, NAMESPACE, errandEvent))
			.satisfies(exception -> {
				assertThat(exception.isConflict()).isTrue();
				assertThat(exception.isCircuitOpen()).isFalse();
				assertThat(exception.getCause()).isSameAs(conflict);
			});
		assertThat(logAppender.list).isEmpty();
	}

	@Test
	void sendErrandEventCircuitOpen() {
		when(clientMock.handleErrandEvent(MUNICIPALITY_ID, NAMESPACE, errandEvent))
			.thenThrow(CallNotPermittedException.createCallNotPermittedException(CircuitBreaker.ofDefaults("pw-drakel")));

		assertThatExceptionOfType(PwDrakelUnavailableException.class)
			.isThrownBy(() -> integration.sendErrandEvent(MUNICIPALITY_ID, NAMESPACE, errandEvent))
			.withMessage("The circuit breaker of pw-drakel is open")
			.satisfies(exception -> {
				assertThat(exception.isCircuitOpen()).isTrue();
				assertThat(exception.isConflict()).isFalse();
			});
	}

	private static Logger logger() {
		return (Logger) LoggerFactory.getLogger(PwDrakelIntegration.class);
	}
}
