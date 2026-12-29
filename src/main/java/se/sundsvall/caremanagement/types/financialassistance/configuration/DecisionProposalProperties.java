package se.sundsvall.caremanagement.types.financialassistance.configuration;

import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "financial-assistance.decision-proposal")
public record DecisionProposalProperties(

	@Positive @DefaultValue("36") int recoveryClaimLookbackMonths) {
}
