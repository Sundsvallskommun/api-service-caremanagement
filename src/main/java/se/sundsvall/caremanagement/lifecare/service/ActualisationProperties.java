package se.sundsvall.caremanagement.lifecare.service;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "lifecare.actualisation")
public record ActualisationProperties(

	@NotBlank @DefaultValue("Ek Återansökan Digital Ekonomiskt bistånd") String type) {
}
