package se.sundsvall.caremanagement.eventlog.web;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

// municipalityId is [0-9]+ so the patterns leave /api-docs and /swagger-ui alone.
@Configuration
class ErrandEventWebConfiguration implements WebMvcConfigurer {

	static final String BUSINESS_API_PATTERN = "/{municipalityId:[0-9]+}/**";
	static final String ERRAND_PATTERN = "/{municipalityId:[0-9]+}/{namespace}/errands/**";

	private final RequireIdentifierInterceptor requireIdentifierInterceptor;
	private final ErrandEventInterceptor errandEventInterceptor;

	ErrandEventWebConfiguration(final RequireIdentifierInterceptor requireIdentifierInterceptor, final ErrandEventInterceptor errandEventInterceptor) {
		this.requireIdentifierInterceptor = requireIdentifierInterceptor;
		this.errandEventInterceptor = errandEventInterceptor;
	}

	@Override
	public void addInterceptors(final InterceptorRegistry registry) {
		registry.addInterceptor(requireIdentifierInterceptor)
			.addPathPatterns(BUSINESS_API_PATTERN);
		registry.addInterceptor(errandEventInterceptor)
			.addPathPatterns(ERRAND_PATTERN);
	}
}
