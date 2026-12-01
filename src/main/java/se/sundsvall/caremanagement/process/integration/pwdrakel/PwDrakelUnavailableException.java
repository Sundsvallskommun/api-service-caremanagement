package se.sundsvall.caremanagement.process.integration.pwdrakel;

import java.io.Serial;

/**
 * An event that did not go through but may later: pw-drakel answered 409 or a 5xx, did not answer in time, could not be
 * reached, or its circuit breaker is open. Thrown to roll back the delivery so the outbox row stays for the next run.
 */
public class PwDrakelUnavailableException extends RuntimeException {

	@Serial
	private static final long serialVersionUID = 1L;

	private final boolean circuitOpen;

	public PwDrakelUnavailableException(final boolean circuitOpen, final Throwable cause) {
		super(toMessage(circuitOpen, cause), cause);
		this.circuitOpen = circuitOpen;
	}

	/** Whether pw-drakel was not called at all because its circuit breaker is open; every other event meets the same. */
	public boolean isCircuitOpen() {
		return circuitOpen;
	}

	private static String toMessage(final boolean circuitOpen, final Throwable cause) {
		if (circuitOpen) {
			return "The circuit breaker of pw-drakel is open";
		}
		return "pw-drakel did not take the event: " + cause.getMessage();
	}
}
