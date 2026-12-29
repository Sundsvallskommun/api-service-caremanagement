package se.sundsvall.caremanagement.process.service;

import se.sundsvall.dept44.support.Identifier;

import static java.util.Objects.nonNull;
import static se.sundsvall.caremanagement.process.integration.pwdrakel.configuration.PwDrakelConfiguration.CLIENT_ID;
import static se.sundsvall.dept44.support.Identifier.Type.AD_ACCOUNT;

public final class ProcessServiceSender {

	private ProcessServiceSender() {}

	public static boolean isPwDrakel() {
		final var sender = Identifier.get();
		return nonNull(sender) && sender.getType() != AD_ACCOUNT && CLIENT_ID.equals(sender.getValue());
	}
}
