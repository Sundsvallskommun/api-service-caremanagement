package se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(description = "The payment methods, payees, purposes, balances and months a payment on the service can use, read from "
	+ "Lifecare")
public record LifecarePaymentOptions(

	@Schema(description = "The payment methods in use on the service") List<LifecarePaymentMethod> paymentMethods,

	@Schema(description = "The active payees") List<LifecarePayee> payees,

	@Schema(description = "The service's posting rows") List<LifecarePaymentPosting> postings,

	@Schema(description = "The service's balances: what is left to pay out, as Lifecare counts it") List<LifecarePaymentBalance> balances,

	@Schema(description = "The months a payment may concern") List<LifecarePaymentConcernMonth> concernMonths,

	@Schema(description = "What the payment form starts from") LifecarePaymentProposal proposal) {
}
