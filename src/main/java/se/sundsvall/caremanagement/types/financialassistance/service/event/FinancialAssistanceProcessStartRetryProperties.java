package se.sundsvall.caremanagement.types.financialassistance.service.event;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "financial-assistance.process-start-retry")
public record FinancialAssistanceProcessStartRetryProperties(

	@DefaultValue("true") boolean enabled,

	@NotBlank @DefaultValue("2281") String municipalityId,

	@NotBlank @DefaultValue("FINANCIAL_ASSISTANCE") String namespace,

	// minAge keeps the job clear of the start that follows an errand's creation; maxAge makes the retrying finite.
	@NotNull @DefaultValue("PT10M") Duration minAge,

	@NotNull @DefaultValue("P7D") Duration maxAge) {
}
