package se.sundsvall.caremanagement.lifecare.integration.integrator;

import java.util.function.Predicate;
import se.sundsvall.caremanagement.lifecare.professionalweb.ProfessionalWebErrors;

/**
 * What counts against the lifecare-integrator client's circuit breaker: everything but an answer from Lifecare that
 * careM
 * passes on (400, 403, 404, 409, 422). A caseworker's refused write is not a failing integrator.
 */
public class LifecareIntegratorCircuitBreakerFailures implements Predicate<Throwable> {

	@Override
	public boolean test(final Throwable failure) {
		return !ProfessionalWebErrors.isPassedOn(failure);
	}
}
