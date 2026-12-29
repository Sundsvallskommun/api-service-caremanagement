package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.Payee;
import generated.se.sundsvall.lifecareintegrator.PaymentBalance;
import generated.se.sundsvall.lifecareintegrator.PaymentConcernMonth;
import generated.se.sundsvall.lifecareintegrator.PaymentMethod;
import generated.se.sundsvall.lifecareintegrator.PaymentOptions;
import generated.se.sundsvall.lifecareintegrator.PaymentPosting;
import generated.se.sundsvall.lifecareintegrator.PaymentProposal;
import generated.se.sundsvall.lifecareintegrator.RegisteredPayment;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentRequest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Made-up persons and accounts shared by the payment tests.
 */
final class LifecarePaymentFixtures {

	static final JsonMapper JSON = JsonMapper.builder().build();

	private LifecarePaymentFixtures() {}

	static JsonNode json(final String text) {
		return JSON.readTree(text);
	}

	static String serialised(final JsonNode node) {
		return JSON.writeValueAsString(node);
	}

	/** What lifecare-integrator offers on the insats: the Adress payee and one account. */
	static PaymentOptions options() {
		return new PaymentOptions()
			.paymentMethods(List.of(new PaymentMethod().code(14).name("Bankgiro via Plusgiro").localNumberEnabled(false).localNumberMandatory(false)))
			.payees(List.of(
				new Payee().id(2147483646).label("Adress").name("Kontoinnehavare A").postalAddress("Sundsvall"),
				new Payee().id(2).label("Konto A").name("Kontoinnehavare A").paymentMethodCode(14).paymentMethod("Bankgiro via Plusgiro").accountNumber("11111111")
					.postalAddress("Sundsvall")))
			.postings(List.of(new PaymentPosting().purpose(1).text("Försörjningsstöd exklusive tillfälligt boende")))
			.balances(List.of(new PaymentBalance().name("Ek. Bistånd 3,00 ").approvedAmount(BigDecimal.valueOf(4)).bookedAmount(BigDecimal.ONE).balanceAmount(BigDecimal.valueOf(3))))
			.concernMonths(List.of(new PaymentConcernMonth().month("2026-09").label("September 2026")))
			.proposal(new PaymentProposal().paymentDate("2026-09-21").amount(BigDecimal.valueOf(3)).payeeId(2));
	}

	static RegisteredPayment registered(final int id, final String payDate, final String concernedMonth, final boolean cancelled) {
		return new RegisteredPayment().id(id).payDate(payDate).concernedMonth(concernedMonth).amount(BigDecimal.ONE).recipient("Kontoinnehavare A")
			.paymentMethod("Bankgiro via Plusgiro").status("Utbetald").cancelled(cancelled);
	}

	/** The caseworker's utbetalning to account 2. */
	static LifecarePaymentRequest payment() {
		return new LifecarePaymentRequest(LocalDate.of(2026, 9, 21), BigDecimal.ONE, "2026-09", 14, 2, 1, null, null, "123", List.of("Ekonomiskt bistånd september"));
	}
}
