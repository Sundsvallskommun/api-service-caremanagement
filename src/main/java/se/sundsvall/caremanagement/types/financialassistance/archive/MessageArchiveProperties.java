package se.sundsvall.caremanagement.types.financialassistance.archive;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "archive.message")
public record MessageArchiveProperties(

	@NotBlank @DefaultValue("2281") String municipalityId,

	@NotBlank @DefaultValue("FINANCIAL_ASSISTANCE") String namespace,

	@PositiveOrZero @DefaultValue("30") int daysAfterClose,

	@NotBlank @DefaultValue("1") String lifecareDocumentType,

	@NotBlank @DefaultValue("1") String lifecareDocumentSenderType,

	@NotBlank @DefaultValue("Meddelanden och bilagor från Draken") String documentLabel,

	@NotBlank @DefaultValue("Sundsvalls kommun") String lifecareSenderName) {
}
