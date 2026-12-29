package se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A payment registered in Lifecare (not the same as paid out)")
public record LifecarePaymentCreated(

	@Schema(description = "Lifecare's id for the new payment", examples = "4") String lifecareId,

	@Schema(description = "Whether the payment was linked to the errand (lifecarePaymentIds). False means it is registered in Lifecare "
		+ "but not linked; it must not be registered again", examples = "true") boolean linkedToErrand) {
}
