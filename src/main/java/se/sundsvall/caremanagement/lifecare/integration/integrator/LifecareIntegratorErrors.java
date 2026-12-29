package se.sundsvall.caremanagement.lifecare.integration.integrator;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import java.util.List;
import java.util.Optional;
import org.springframework.modulith.NamedInterface;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;

/**
 * Tells the kinds of lifecare-integrator failure apart, for the callers that act on which one it was.
 */
@NamedInterface("integrator")
public final class LifecareIntegratorErrors {

	/**
	 * The integrator's statuses careM passes on as Lifecare's answers.
	 */
	private static final List<Integer> PASSED_ON_STATUSES = List.of(400, 403, 404, 409, 422);

	private LifecareIntegratorErrors() {}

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
}
