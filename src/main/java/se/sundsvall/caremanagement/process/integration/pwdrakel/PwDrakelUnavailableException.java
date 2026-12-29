package se.sundsvall.caremanagement.process.integration.pwdrakel;

import java.io.Serial;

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

	public boolean isCircuitOpen() {
		return circuitOpen;
	}

	// pw-drakel answers 409 when no step of the process waits for the event yet.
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
