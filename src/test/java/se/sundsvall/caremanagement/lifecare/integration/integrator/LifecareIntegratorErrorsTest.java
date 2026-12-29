package se.sundsvall.caremanagement.lifecare.integration.integrator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import se.sundsvall.dept44.problem.Problem;

import static org.assertj.core.api.Assertions.assertThat;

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
		401, 500, 502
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
}
