package se.sundsvall.caremanagement.eventlog.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import se.sundsvall.dept44.support.Identifier;

import static io.swagger.v3.oas.models.security.SecurityScheme.In.HEADER;
import static io.swagger.v3.oas.models.security.SecurityScheme.Type.APIKEY;

// A global apiKey scheme, not a per-operation header: Swagger UI would send both, and the comma-joined value does
// not parse as an Identifier.
@Configuration
class IdentifierOpenApiConfiguration {

	static final String SCHEME_NAME = "sentBy";

	@Bean
	OpenApiCustomizer sentByHeaderCustomizer() {
		return openApi -> {
			if (openApi.getComponents() == null) {
				openApi.setComponents(new Components());
			}
			openApi.getComponents().addSecuritySchemes(SCHEME_NAME, new SecurityScheme()
				.type(APIKEY)
				.in(HEADER)
				.name(Identifier.HEADER_NAME)
				.description("Caller identity, e.g. 'joe001doe; type=adAccount' or '<uuid>; type=partyId'. Not authentication - it is the actor recorded in the errand event log."));
			openApi.addSecurityItem(new SecurityRequirement().addList(SCHEME_NAME));
		};
	}
}
