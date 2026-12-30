package se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

import static org.springframework.format.annotation.DateTimeFormat.ISO.DATE;

@Schema(description = "A decision as the caseworker saves it on the decision tab, written to Lifecare: created the first time, "
	+ "changed after that.")
public record LifecareDecisionSaveRequest(
	@Schema(description = "Lifecare's decision type code, from the decision types the service offers", examples = "153", requiredMode = Schema.RequiredMode.REQUIRED) @NotNull Integer decisionCode,
	@Schema(description = "The decision date; Lifecare's proposal (today) when left out", examples = "2026-09-23") @DateTimeFormat(iso = DATE) LocalDate date,
	@Schema(description = "Start of the period the decision covers", examples = "2026-09-01") @DateTimeFormat(iso = DATE) LocalDate periodFrom,
	@Schema(description = "End of the period the decision covers", examples = "2026-09-30") @DateTimeFormat(iso = DATE) LocalDate periodTo,
	@Schema(description = "The amount; 0 when left out", examples = "3000") BigDecimal amount,
	@Schema(description = "Lifecare's code for the applicant's reason, from the reasons of the decision type", examples = "19") Integer reasonCode,
	@Schema(description = "The decision message as HTML", examples = "<p>Beslut</p>") @Size(max = 1048576) String decisionMessage,
	@Schema(description = "Save the decision write-protected in Lifecare (its message locked), after which it can no longer be changed "
		+ "here. 422 when the decision message has no text, since Lifecare only allows it then.", examples = "false") Boolean writeProtect,
	@Schema(description = "Lifecare's code for the co-applicant's reason, from the same reasons as the applicant's. Required when the "
		+ "household has a co-applicant in Lifecare and the decision carries a reason; ignored without a co-applicant.", examples = "1") Integer coApplicantReasonCode) {
}
