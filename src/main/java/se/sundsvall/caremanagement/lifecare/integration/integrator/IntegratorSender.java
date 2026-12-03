package se.sundsvall.caremanagement.lifecare.integration.integrator;

import se.sundsvall.dept44.support.Identifier;

/**
 * The X-Sent-By value careM passes on a call to lifecare-integrator, which refuses a call without one.
 */
public final class IntegratorSender {

	public static final String SYSTEM_SENDER = "caremanagement; type=custom";

	private IntegratorSender() {}

	/**
	 * careM itself when the call has no caller, as in an event listener or a scheduled job, and {@code null} when it has
	 * one. dept44's Feign interceptor already sends the caller and Feign appends header values, so passing the caller
	 * as well would send the header twice. A {@code null} header is left out.
	 */
	public static String resolveSenderWhenNoCaller() {
		if (Identifier.get() == null) {
			return SYSTEM_SENDER;
		}
		return null;
	}
}
