package se.sundsvall.caremanagement.lifecare.integration.integrator.configuration;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import se.sundsvall.dept44.support.Identifier;

/**
 * Sends careM itself as the user when a call to lifecare-integrator has no caller identity, as in an event listener or
 * a scheduled job. lifecare-integrator refuses a call without X-Sent-By. On a request thread dept44 sends the caller.
 */
public class SystemSenderInterceptor implements RequestInterceptor {

	static final String SYSTEM_SENDER = "caremanagement; type=custom";

	@Override
	public void apply(final RequestTemplate template) {
		if (Identifier.get() == null) {
			template.header(Identifier.HEADER_NAME, SYSTEM_SENDER);
		}
	}
}
