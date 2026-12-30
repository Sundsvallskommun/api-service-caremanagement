package se.sundsvall.caremanagement.conversation.spi;

public enum Direction {

	INBOUND("CLIENT"),
	OUTBOUND("CASEWORKER");

	private final String role;

	Direction(final String role) {
		this.role = role;
	}

	public String role() {
		return role;
	}

	public Direction opposite() {
		return switch (this) {
			case INBOUND -> OUTBOUND;
			case OUTBOUND -> INBOUND;
		};
	}
}
