package se.sundsvall.caremanagement.lifecare.integration.integrator;

import feign.Client;
import feign.Feign;
import feign.Request;
import feign.Response;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.openfeign.support.SpringMvcContract;

import static org.assertj.core.api.Assertions.assertThat;

class LifecareIntegratorClientTest {

	private final AtomicReference<Request> sent = new AtomicReference<>();

	private final LifecareIntegratorClient client = Feign.builder()
		.contract(new SpringMvcContract())
		.client(captureRequests())
		.target(LifecareIntegratorClient.class, "http://lifecare-integrator");

	@Test
	void sendsTheErrandIdAsReference() {
		client.getDocumentContent("2281", "b82bd8ac-1507-4d9a-958d-369261eecc15", null, "doc-1");

		assertThat(sent.get().headers()).containsEntry("X-Reference", List.of("b82bd8ac-1507-4d9a-958d-369261eecc15"));
	}

	@Test
	void sendsNoReferenceWithoutAnErrand() {
		client.getDocumentContent("2281", null, null, "doc-1");

		assertThat(sent.get().headers()).doesNotContainKey("X-Reference");
	}

	@Test
	void sendsTheGivenSender() {
		client.getDocumentContent("2281", null, "caremanagement; type=custom", "doc-1");

		assertThat(sent.get().headers()).containsEntry("X-Sent-By", List.of("caremanagement; type=custom"));
	}

	@Test
	void sendsNoSenderOfItsOwnWhenNoneIsGiven() {
		client.getDocumentContent("2281", null, null, "doc-1");

		assertThat(sent.get().headers()).doesNotContainKey("X-Sent-By");
	}

	private Client captureRequests() {
		return (request, options) -> {
			sent.set(request);
			return Response.builder()
				.status(200)
				.request(request)
				.headers(Map.of())
				.body(new byte[0])
				.build();
		};
	}
}
