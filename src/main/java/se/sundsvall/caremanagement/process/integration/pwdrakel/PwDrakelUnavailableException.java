package se.sundsvall.caremanagement.process.integration.pwdrakel;

import java.io.Serial;

/**
 * An event that did not go through but may later: pw-drakel gave any answer but 400 and 422, did not answer in time,
 * could not be reached, or its circuit breaker is open. Thrown to roll back the delivery so the outbox row stays.
 */
public class PwDrakelUnavailableException extends RuntimeException {

	@Serial
	private static final long serialVersionUID = 1L;

	private final boolean circuitOpen;
	private final boolean conflict;

	public PwDrakelUnavailableException(final boolean circuitOpen, final Throwable cause) {
		this(circuitOpen, false, cause);
	}

	public PwDrakelUnavailableException(final boolean circuitOpen, final boolean conflict, final Throwable cause) {
		super(toMessage(circuitOpen, cause), cause);
		this.circuitOpen = circuitOpen;
		this.conflict = conflict;
	}

	/** Whether pw-drakel was not called at all because its circuit breaker is open; every other event meets the same. */
	public boolean isCircuitOpen() {
		return circuitOpen;
	}

	/** Whether pw-drakel answered 409: the process is not ready for the event yet. */
	public boolean isConflict() {
		return conflict;
	}

	private static String toMessage(final boolean circuitOpen, final Throwable cause) {
		if (circuitOpen) {
			return "The circuit breaker of pw-drakel is open";
		}
		return "pw-drakel did not take the event: " + cause.getMessage();
	}
}
