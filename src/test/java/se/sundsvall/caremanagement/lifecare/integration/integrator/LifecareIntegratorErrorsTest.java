package se.sundsvall.caremanagement.lifecare.integration.integrator;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import se.sundsvall.dept44.problem.Problem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

class LifecareIntegratorErrorsTest {

	@ParameterizedTest
	@ValueSource(ints = {
		400, 403, 404, 409, 422
	})
	void anAnswerFromLifecareIsPassedOn(final int status) {
		assertThat(LifecareIntegratorErrors.isPassedOn(Problem.valueOf(HttpStatus.valueOf(status), "x"))).isTrue();
	}

	@ParameterizedTest
	@ValueSource(ints = {
		401, 500, 502, 503
	})
	void anyOtherStatusIsNotPassedOn(final int status) {
		assertThat(LifecareIntegratorErrors.isPassedOn(Problem.valueOf(HttpStatus.valueOf(status), "x"))).isFalse();
	}

	@Test
	void aProblemWithoutAStatusIsNotPassedOn() {
		assertThat(LifecareIntegratorErrors.isPassedOn(Problem.builder().withDetail("x").build())).isFalse();
	}

	@Test
	void aFailureThatIsNoProblemIsNotPassedOn() {
		assertThat(LifecareIntegratorErrors.isPassedOn(new IllegalStateException("connection reset"))).isFalse();
	}

	@Test
	void aRefusalWithoutTryingSentNothing() {
		assertThat(LifecareIntegratorErrors.isNothingSent(Problem.valueOf(SERVICE_UNAVAILABLE, "x"))).isTrue();
		assertThat(LifecareIntegratorErrors.isNothingSent(LifecareIntegratorErrors.fromIntegrator(503, new byte[0]))).isTrue();
	}

	@Test
	void anOpenCircuitSentNothing() {
		assertThat(LifecareIntegratorErrors.isNothingSent(CallNotPermittedException.createCallNotPermittedException(CircuitBreaker.ofDefaults("x")))).isTrue();
	}

	@Test
	void anyOtherFailureMayHaveBeenSent() {
		assertThat(LifecareIntegratorErrors.isNothingSent(Problem.valueOf(BAD_GATEWAY, "x"))).isFalse();
		assertThat(LifecareIntegratorErrors.isNothingSent(new IllegalStateException("Read timed out"))).isFalse();
	}
}
