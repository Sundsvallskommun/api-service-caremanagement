package se.sundsvall.caremanagement.lifecare.integration.integrator;

import feign.Request;
import feign.Response;
import feign.RetryableException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LifecareIntegratorErrorDecoderTest {

	private final LifecareIntegratorErrorDecoder decoder = new LifecareIntegratorErrorDecoder();

	@ParameterizedTest
	@ValueSource(ints = {
		400, 403, 404, 409, 422
	})
	void keepsTheIntegratorsStatusAndDetail(final int status) {
		final var problem = decode(status, "{\"title\":\"x\",\"status\":%d,\"detail\":\"Datum i framtiden\"}".formatted(status));

		assertThat(problem.getStatus().value()).isEqualTo(status);
		assertThat(problem.getDetail()).isEqualTo("Datum i framtiden");
	}

	@ParameterizedTest
	@ValueSource(ints = {
		401, 500, 502, 504
	})
	void anyOtherStatusIsABadGatewayWithTheIntegratorsDetail(final int status) {
		final var problem = decode(status, "{\"title\":\"Bad Gateway\",\"status\":%d,\"detail\":\"Lifecare svarade inte\"}".formatted(status));

		assertThat(problem.getStatus().value()).isEqualTo(502);
		assertThat(problem.getDetail()).isEqualTo("Lifecare svarade inte");
	}

	@Test
	void aRefusalWithoutTryingKeepsItsServiceUnavailable() {
		final var problem = decode(503, "{\"title\":\"Service Unavailable\",\"status\":503,\"detail\":\"Nothing is sent\"}");

		assertThat(problem.getStatus().value()).isEqualTo(503);
		assertThat(problem.getDetail()).isEqualTo("Nothing is sent");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', nullValues = "NULL", value = {
		"422|{\"title\":\"Unprocessable Content\",\"status\":422}|422|lifecare-integrator answered 422",
		"404|{\"detail\":\"   \"}|404|lifecare-integrator answered 404",
		"400|not json|400|lifecare-integrator answered 400",
		"500|NULL|502|lifecare-integrator answered 500",
		"403|{\"detail\":42}|403|lifecare-integrator answered 403"
	})
	void aProblemWithoutADetailGetsAStandardTextWithTheStatus(final int status, final String body, final int expectedStatus, final String expectedDetail) {
		final var problem = decode(status, body);

		assertThat(problem.getStatus().value()).isEqualTo(expectedStatus);
		assertThat(problem.getDetail()).isEqualTo(expectedDetail);
	}

	@Test
	void theDetailIsTrimmed() {
		final var problem = decode(422, "{\"detail\":\"  Fel datum \"}");

		assertThat(problem.getDetail()).isEqualTo("Fel datum");
	}

	@Test
	void aBodyThatCannotBeReadGetsAStandardTextWithTheStatus() throws IOException {
		final var unreadable = mock(Response.Body.class);
		when(unreadable.asInputStream()).thenThrow(new IOException("socket gone"));

		final var problem = decode(responseBuilder(422).body(unreadable).build());

		assertThat(problem.getStatus().value()).isEqualTo(422);
		assertThat(problem.getDetail()).isEqualTo("lifecare-integrator answered 422");
	}

	@Test
	void aRejectedTokenIsRetryableSoThatTheTokenIsRenewed() {
		final var response = responseBuilder(401)
			.headers(Map.of("WWW-Authenticate", List.of("Bearer error=\"invalid_token\"")))
			.body("{\"detail\":\"Invalid Credentials\"}", StandardCharsets.UTF_8)
			.build();

		final var exception = decoder.decode("LifecareIntegratorClient#x()", response);

		assertThat(exception).isInstanceOfSatisfying(RetryableException.class, retryable -> assertThat(retryable.status()).isEqualTo(401));
		assertThat(exception.getCause()).isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus().value()).isEqualTo(502));
	}

	@Test
	void anUnauthorizedAnswerWithoutARejectedTokenIsABadGateway() {
		final var response = responseBuilder(401)
			.headers(Map.of("WWW-Authenticate", List.of("Bearer error=\"insufficient_scope\"")))
			.build();

		final var problem = decode(response);

		assertThat(problem.getStatus().value()).isEqualTo(502);
		assertThat(problem.getDetail()).isEqualTo("lifecare-integrator answered 401");
	}

	private ThrowableProblem decode(final int status, final String body) {
		final var bytes = Optional.ofNullable(body).map(text -> text.getBytes(StandardCharsets.UTF_8)).orElse(null);
		return decode(responseBuilder(status).body(bytes).build());
	}

	private static Response.Builder responseBuilder(final int status) {
		return Response.builder()
			.status(status)
			.reason("reason")
			.request(Request.create(Request.HttpMethod.GET, "http://integrator/2281/professional-web/x", Map.of(), null, StandardCharsets.UTF_8, null))
			.headers(Map.of());
	}

	private ThrowableProblem decode(final Response response) {
		final var exception = decoder.decode("LifecareIntegratorClient#x()", response);
		assertThat(exception).isInstanceOf(ThrowableProblem.class);
		return (ThrowableProblem) exception;
	}
}
