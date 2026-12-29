package se.sundsvall.caremanagement.lifecare.integration.integrator.configuration;

import feign.Logger;
import feign.RequestTemplate;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.openfeign.FeignBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import se.sundsvall.dept44.configuration.feign.FeignConfiguration;
import se.sundsvall.dept44.configuration.feign.FeignMultiCustomizer;
import se.sundsvall.dept44.configuration.feign.decoder.ProblemErrorDecoder;
import se.sundsvall.dept44.support.Identifier;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;

@Import(FeignConfiguration.class)
@EnableConfigurationProperties(LifecareIntegratorProperties.class)
public class LifecareIntegratorConfiguration {

	public static final String CLIENT_ID = "lifecare-integrator";
	public static final String REFERENCE_HEADER = "X-Reference";
	public static final String SYSTEM_SENDER = "caremanagement; type=custom";

	@Bean
	FeignBuilderCustomizer lifecareIntegratorFeignBuilderCustomizer(final LifecareIntegratorProperties properties,
		final ClientRegistrationRepository clientRegistrationRepository) {

		return FeignMultiCustomizer.create()
			.withErrorDecoder(new ProblemErrorDecoder(CLIENT_ID, List.of(BAD_REQUEST.value(), FORBIDDEN.value(), NOT_FOUND.value(), CONFLICT.value(),
				UNPROCESSABLE_CONTENT.value(), SERVICE_UNAVAILABLE.value())))
			.withRequestInterceptor(LifecareIntegratorConfiguration::addSystemSenderWhenNoCaller)
			// Pinned to NONE whatever the configured log level: the calls carry partyIds and income data.
			.withCustomizer(builder -> builder.logLevel(Logger.Level.NONE))
			.withRequestTimeoutsInSeconds(properties.connectTimeout(), properties.readTimeout())
			.withRetryableOAuth2InterceptorForClientRegistration(clientRegistrationRepository.findByRegistrationId(CLIENT_ID))
			.composeCustomizersToOne();
	}

	static void addSystemSenderWhenNoCaller(final RequestTemplate template) {
		if (Identifier.get() == null) {
			template.header(Identifier.HEADER_NAME, SYSTEM_SENDER);
		}
	}
}
