package se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A posting row on the service: a purpose a payment can be booked on")
public record LifecarePaymentPosting(

	@Schema(description = "Lifecare's purpose code, which the payment keeps as its posting", examples = "1") Integer purpose,

	@Schema(description = "The purpose's text", examples = "Försörjningsstöd exklusive tillfälligt boende") String text) {
}
