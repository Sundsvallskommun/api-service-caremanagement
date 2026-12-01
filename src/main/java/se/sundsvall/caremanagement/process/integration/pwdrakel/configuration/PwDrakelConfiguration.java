package se.sundsvall.caremanagement.process.integration.pwdrakel.configuration;

import java.util.List;
import org.springframework.cloud.openfeign.FeignBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import se.sundsvall.dept44.configuration.feign.FeignConfiguration;
import se.sundsvall.dept44.configuration.feign.FeignMultiCustomizer;
import se.sundsvall.dept44.configuration.feign.decoder.ProblemErrorDecoder;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;

@Import(FeignConfiguration.class)
public class PwDrakelConfiguration {

	public static final String CLIENT_ID = "pw-drakel";

	/**
	 * Kept as themselves rather than turned into a bad gateway, so the relay can tell a refusal for good (400, 422) and a
	 * process not yet ready for the event (409) apart.
	 */
	private static final List<Integer> BYPASS_RESPONSE_CODES = List.of(BAD_REQUEST.value(), CONFLICT.value(), UNPROCESSABLE_CONTENT.value());

	@Bean
	FeignBuilderCustomizer feignBuilderCustomizer(final PwDrakelProperties pwDrakelProperties, final ClientRegistrationRepository clientRegistrationRepository) {
		return FeignMultiCustomizer.create()
			.withErrorDecoder(new ProblemErrorDecoder(CLIENT_ID, BYPASS_RESPONSE_CODES))
			.withRequestTimeoutsInSeconds(pwDrakelProperties.connectTimeout(), pwDrakelProperties.readTimeout())
			.withRetryableOAuth2InterceptorForClientRegistration(clientRegistrationRepository.findByRegistrationId(CLIENT_ID))
			.composeCustomizersToOne();
	}
}
