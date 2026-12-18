package se.sundsvall.caremanagement.lifecare.service;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * The Lifecare actualisation type whose accepted service types identify the person's open EB insats. Configured
 * because it is a Lifecare catalogue entry, not our own: a renamed entry has to be followable without a release.
 * Matched on name, case- and whitespace-insensitive.
 *
 * @param type the actualisation type for an återansökan, e.g. {@code Ek Återansökan Digital Ekonomiskt bistånd}
 */
@Validated
@ConfigurationProperties(prefix = "lifecare.actualisation")
public record ActualisationProperties(

	@NotBlank @DefaultValue("Ek Återansökan Digital Ekonomiskt bistånd") String type) {
}
