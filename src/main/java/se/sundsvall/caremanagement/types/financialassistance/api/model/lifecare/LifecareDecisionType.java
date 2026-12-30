package se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare;

import io.swagger.v3.oas.annotations.media.Schema;

import static io.swagger.v3.oas.annotations.media.Schema.AccessMode.READ_ONLY;

@Schema(description = "A decision type the errand's Lifecare service offers.", accessMode = READ_ONLY)
public record LifecareDecisionType(
	@Schema(description = "Lifecare's decision type code", examples = "153") Integer code,
	@Schema(description = "The decision type's name", examples = "Ek Ekonomiskt bistånd 12 kap 1, 7 §§ SoL, bifall") String name,
	@Schema(description = "The outcome for the type, BIFALL or AVSLAG; absent for a type that cannot be registered here yet",
		examples = "BIFALL",
		allowableValues = {
			"BIFALL", "AVSLAG"
		}) String outcome) {
}
