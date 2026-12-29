package se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

@Schema(description = "What the payment form starts from: Lifecare's own figures, all changeable")
public record LifecarePaymentProposal(

	@Schema(description = "Lifecare's proposed payment date", examples = "2026-09-23") String paymentDate,

	@Schema(description = "The first month Lifecare lets a payment concern, yyyy-MM", examples = "2026-09") String concernedMonth,

	@Schema(description = "What is left on the service's balances; absent when nothing is left", examples = "3000") BigDecimal amount,

	@Schema(description = "The payee of the latest standing payment on the service, when still an active payee", examples = "2") Integer payeeId) {
}
