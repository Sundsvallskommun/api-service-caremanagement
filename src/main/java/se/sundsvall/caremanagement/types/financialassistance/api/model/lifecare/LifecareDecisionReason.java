package se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare;

import io.swagger.v3.oas.annotations.media.Schema;

import static io.swagger.v3.oas.annotations.media.Schema.AccessMode.READ_ONLY;

@Schema(description = "A reason a decision of the decision type can carry, under the heading it sits in.", accessMode = READ_ONLY)
public record LifecareDecisionReason(
	@Schema(description = "Lifecare's reasonCode", examples = "19") Integer code,
	@Schema(description = "The reason as Lifecare words it", examples = "Arbetar deltid ofrivilligt, otillräcklig inkomst") String name,
	@Schema(description = "The heading the reason sits under", examples = "Arbetar deltid, ofrivilligt") String header) {
}
