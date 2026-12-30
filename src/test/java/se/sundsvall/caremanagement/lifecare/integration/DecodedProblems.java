package se.sundsvall.caremanagement.lifecare.integration;

import feign.Request;
import feign.RequestTemplate;
import feign.Response;
import feign.codec.ErrorDecoder;
import java.util.Map;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static java.nio.charset.StandardCharsets.UTF_8;

public final class DecodedProblems {

	private DecodedProblems() {}

	public static ThrowableProblem decode(final ErrorDecoder decoder, final int status, final String body) {
		final var request = Request.create(Request.HttpMethod.GET, "http://upstream/person", Map.of(), null, UTF_8, new RequestTemplate());
		final var response = Response.builder()
			.status(status)
			.request(request)
			.headers(Map.of());
		if (body != null) {
			response.body(body, UTF_8);
		}
		return (ThrowableProblem) decoder.decode("Client#getPerson", response.build());
	}
}
