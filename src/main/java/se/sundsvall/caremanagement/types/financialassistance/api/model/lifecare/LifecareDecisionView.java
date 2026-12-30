package se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

import static io.swagger.v3.oas.annotations.media.Schema.AccessMode.READ_ONLY;

@Schema(description = "The errand's decision as it stands in Lifecare.", accessMode = READ_ONLY)
public record LifecareDecisionView(
	@Schema(description = "Lifecare's decisionId", examples = "98") Integer id,
	@Schema(description = "Lifecare's decision type code", examples = "153") Integer decisionCode,
	@Schema(description = "The outcome for the decision type, BIFALL or AVSLAG; absent for a type that cannot be registered here",
		examples = "BIFALL",
		allowableValues = {
			"BIFALL", "AVSLAG"
		}) String outcome,
	@Schema(description = "The decision date, yyyy-MM-dd; empty when Lifecare has none", examples = "2026-09-23") String date,
	@Schema(description = "Start of the period the decision covers, yyyy-MM-dd", examples = "2026-09-01") String periodFrom,
	@Schema(description = "End of the period the decision covers, yyyy-MM-dd", examples = "2026-09-30") String periodTo,
	@Schema(description = "The amount, 0 when none", examples = "3000") BigDecimal amount,
	@Schema(description = "Lifecare's reason code; absent when the decision has none", examples = "19") Integer reasonCode,
	@Schema(description = "The reason as Lifecare words it", examples = "Arbetar deltid ofrivilligt, otillräcklig inkomst") String reason,
	@Schema(description = "The decision message as HTML", examples = "<p>Beslut</p>") String message,
	@Schema(description = "Lifecare has locked the decision message; the decision can no longer be changed here", examples = "false") boolean locked,
	@Schema(description = "Lifecare's code for the co-applicant's reason; absent without a co-applicant or reason", examples = "2") Integer coApplicantReasonCode,
	@Schema(description = "The co-applicant's reason as Lifecare words it; what finalize takes as coApplicantReason", examples = "Arbetslös, väntar på ersättning/stöd") String coApplicantReason) {
}
