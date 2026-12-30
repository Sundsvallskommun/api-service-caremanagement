package se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(description = "A balance on the service: what the decision granted, what is already booked and what is left")
public record LifecarePaymentBalance(

	@Schema(description = "The balance's name", examples = "Ek. Bistånd") String name,

	@Schema(description = "What the decision granted", examples = "4000") BigDecimal approvedAmount,

	@Schema(description = "What is already booked", examples = "1000") BigDecimal bookedAmount,

	@Schema(description = "What is left to pay out", examples = "3000") BigDecimal balanceAmount) {
}
