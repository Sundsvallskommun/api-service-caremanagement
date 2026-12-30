package se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare;

import io.swagger.v3.oas.annotations.media.Schema;

import static io.swagger.v3.oas.annotations.media.Schema.AccessMode.READ_ONLY;

@Schema(description = "Which of the errand's sections Lifecare has as done: the checks on the calculation, decision and payment tabs.", accessMode = READ_ONLY)
public record LifecareSectionStatus(
	@Schema(description = "The errand's calculation is saved as final in Lifecare", examples = "true") boolean calculationFinalized,
	@Schema(description = "The errand's decision is saved in Lifecare", examples = "true") boolean decisionSaved,
	@Schema(description = "A payment for the errand's month is registered in Lifecare", examples = "false") boolean paymentRegistered) {
}
