package se.sundsvall.caremanagement.process.integration.db.model;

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

	public boolean isTerminal() {
		return terminal;
	}
}
