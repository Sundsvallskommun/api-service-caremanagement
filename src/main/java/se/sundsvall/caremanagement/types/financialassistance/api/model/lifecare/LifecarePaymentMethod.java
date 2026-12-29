package se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A payment method the service offers, as Lifecare lists it")
public record LifecarePaymentMethod(

	@Schema(description = "Lifecare's payment method code", examples = "14") Integer code,

	@Schema(description = "The payment method's name", examples = "Bankgiro via Plusgiro") String name,

	@Schema(description = "Whether the local payment number is open for this payment method", examples = "false") boolean localNumberEnabled,

	@Schema(description = "Whether the local payment number must be filled in for this payment method", examples = "false") boolean localNumberMandatory) {
}
