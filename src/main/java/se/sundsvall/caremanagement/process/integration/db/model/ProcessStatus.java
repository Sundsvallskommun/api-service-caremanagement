package se.sundsvall.caremanagement.process.integration.db.model;

/** The state of a process instance, as pw-drakel reports it. */
public enum ProcessStatus {

	RUNNING(false),
	WAITING(false),
	RETRYING(false),
	COMPLETED(true),
	FAILED(true);

	private final boolean terminal;

	ProcessStatus(final boolean terminal) {
		this.terminal = terminal;
	}

	/** Whether the process has run its course. A terminal instance gives up the errand's one live place. */
	public boolean isTerminal() {
		return terminal;
	}

	/** Every state but COMPLETED: a FAILED instance may stand on an incident, still listening for a signal. */
	public boolean isTakingSignals() {
		return this != COMPLETED;
	}
}
