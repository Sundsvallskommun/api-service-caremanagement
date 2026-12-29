package se.sundsvall.caremanagement.lifecare.integration.integrator;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.modulith.NamedInterface;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

/**
 * Maps errors from lifecare-integrator onto careM's problems. Lifecare's sentence in the integrator's detail is passed
 * on, because a caseworker whose write was refused has to see why in Lifecare's words.
 */
@NamedInterface("integrator")
public final class LifecareIntegratorErrors {

	/**
	 * The integrator's statuses careM passes on as Lifecare's answers. Its 503 keeps its status as well; any other is a
	 * 502.
	 */
	private static final List<Integer> PASSED_ON_STATUSES = List.of(400, 403, 404, 409, 422);

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private LifecareIntegratorErrors() {}

	public static ThrowableProblem fromIntegrator(final int status, final byte[] body) {
		final var detail = integratorDetail(body).orElse("lifecare-integrator answered " + status);
		if (PASSED_ON_STATUSES.contains(status) || status == SERVICE_UNAVAILABLE.value()) {
			return Problem.valueOf(HttpStatus.valueOf(status), detail);
		}
		return Problem.valueOf(BAD_GATEWAY, detail);
	}

	/**
	 * Whether a failure is an answer from Lifecare that careM passes on (400, 403, 404, 409, 422), as opposed to the
	 * integrator or Lifecare not answering. After a Create, only the latter leaves it uncertain whether it was written.
	 */
	public static boolean isPassedOn(final Throwable failure) {
		return failure instanceof final ThrowableProblem problem
			&& Optional.ofNullable(problem.getStatus()).map(status -> PASSED_ON_STATUSES.contains(status.value())).orElse(false);
	}

	/**
	 * Whether a failed call never reached Lifecare: the integrator refused it at once (503), or careM's own circuit
	 * breaker did not let it out.
	 */
	public static boolean isNothingSent(final Throwable failure) {
		if (failure instanceof CallNotPermittedException) {
			return true;
		}
		return failure instanceof final ThrowableProblem problem && problem.getStatus() == SERVICE_UNAVAILABLE;
	}

	private static Optional<String> integratorDetail(final byte[] body) {
		if (body.length == 0) {
			return Optional.empty();
		}
		try {
			return Optional.ofNullable(JSON.readTree(body).get("detail"))
				.filter(value -> value.isString() && !value.asString().isBlank())
				.map(value -> value.asString().trim());
		} catch (final JacksonException _) {
			return Optional.empty();
		}
	}
}
