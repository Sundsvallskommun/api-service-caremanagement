package se.sundsvall.caremanagement.lifecare.integration.integrator.configuration;

import feign.RequestTemplate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import se.sundsvall.dept44.support.Identifier;

import static org.assertj.core.api.Assertions.assertThat;

class SystemSenderInterceptorTest {

	private final SystemSenderInterceptor interceptor = new SystemSenderInterceptor();

	@AfterEach
	void removeIdentifier() {
		Identifier.remove();
	}

	@Test
	void sendsCareManagementWhenThereIsNoCaller() {
		final var template = new RequestTemplate();

		interceptor.apply(template);

		assertThat(template.headers()).containsEntry("X-Sent-By", List.of("caremanagement; type=custom"));
	}

	@Test
	void leavesTheCallerToDept44() {
		Identifier.set(Identifier.parse("joe01doe; type=adAccount"));
		final var template = new RequestTemplate();

		interceptor.apply(template);

		assertThat(template.headers()).doesNotContainKey("X-Sent-By");
	}
}
