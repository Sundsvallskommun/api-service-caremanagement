package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.Payee;
import generated.se.sundsvall.lifecareintegrator.PaymentConcernMonth;
import generated.se.sundsvall.lifecareintegrator.PaymentOptions;
import generated.se.sundsvall.lifecareintegrator.PaymentRecipient;
import generated.se.sundsvall.lifecareintegrator.RegisteredPayment;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePayee;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentBalance;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentConcernMonth;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentMethod;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentPosting;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentProposal;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentRecipient;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentStatus;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareRegisteredPayment;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentFixtures.options;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentFixtures.payment;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentFixtures.registered;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentMapper.toPayee;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentMapper.toPaymentOptions;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentMapper.toPaymentProposal;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentMapper.toPaymentStatus;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentMapper.toRegisterPaymentRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentMapper.toRegisteredPayments;

class LifecarePaymentMapperTest {

	/** The insats's utbetalningar: 4 stands for September, a newer 5 is makulerad, 3 stands for August. */
	private static final List<RegisteredPayment> REGISTERED = List.of(
		registered(4, "2026-09-21", "2026-09", false),
		registered(5, "2026-09-22", "2026-09", true),
		registered(3, "2026-08-21", "2026-08", false));

	@Test
	void mapsWhatTheIntegratorOffers() {
		final var options = toPaymentOptions(options(), "2026-09");

		assertThat(options.paymentMethods()).containsExactly(new LifecarePaymentMethod(14, "Bankgiro via Plusgiro", false, false));
		assertThat(options.payees()).extracting(LifecarePayee::id).containsExactly(2147483646, 2);
		assertThat(options.payees().getFirst().toRegisteredAddress()).isTrue();
		assertThat(options.payees().getFirst().paymentMethod()).isEmpty();
		assertThat(options.payees().get(1)).isEqualTo(new LifecarePayee(2, "Konto A", "Kontoinnehavare A", 14, "Bankgiro via Plusgiro", "", "11111111", "", "", "",
			"Sundsvall", false));
		assertThat(options.postings()).containsExactly(new LifecarePaymentPosting(1, "Försörjningsstöd exklusive tillfälligt boende"));
		assertThat(options.balances()).containsExactly(new LifecarePaymentBalance("Ek. Bistånd 3,00", BigDecimal.valueOf(4), BigDecimal.ONE, BigDecimal.valueOf(3)));
		assertThat(options.concernMonths()).containsExactly(new LifecarePaymentConcernMonth("2026-09", "September 2026"));
		assertThat(options.proposal()).isEqualTo(new LifecarePaymentProposal("2026-09-21", "2026-09", BigDecimal.valueOf(3), 2));
	}

	@Test
	void mapsAnEmptyAnswerToEmptyOptions() {
		final var bare = new PaymentOptions().paymentMethods(null).payees(null).postings(null).balances(null).concernMonths(null);

		final var options = toPaymentOptions(bare, null);

		assertThat(options.paymentMethods()).isEmpty();
		assertThat(options.payees()).isEmpty();
		assertThat(options.postings()).isEmpty();
		assertThat(options.balances()).isEmpty();
		assertThat(options.concernMonths()).isEmpty();
		assertThat(options.proposal()).isEqualTo(new LifecarePaymentProposal(null, null, null, null));
	}

	@Test
	void mapsAPayeeWithoutDetailsToBlanks() {
		assertThat(toPayee(new Payee().id(8))).isEqualTo(new LifecarePayee(8, "", "", null, "", "", "", "", "", "", "", false));
	}

	@Test
	void proposesTheErrandsMonthWhenLifecareOffersIt() {
		final var months = List.of(new PaymentConcernMonth().month("2026-09"), new PaymentConcernMonth().month("2026-10"));

		assertThat(toPaymentProposal(null, months, "2026-10").concernedMonth()).isEqualTo("2026-10");
		assertThat(toPaymentProposal(null, months, "2026-11").concernedMonth()).isEqualTo("2026-09");
		assertThat(toPaymentProposal(null, months, null).concernedMonth()).isEqualTo("2026-09");
		assertThat(toPaymentProposal(null, List.of(), "2026-09").concernedMonth()).isNull();
		assertThat(toPaymentProposal(null, List.of(new PaymentConcernMonth(), months.get(1)), "2026-09").concernedMonth()).isEqualTo("2026-10");
	}

	@Test
	void listsTheRegisteredPaymentsNewestFirst() {
		final var unnamed = new RegisteredPayment().id(6);
		final var payments = toRegisteredPayments(new ArrayList<>(List.of(REGISTERED.get(0), REGISTERED.get(1), REGISTERED.get(2), unnamed)));

		assertThat(payments).containsExactly(
			new LifecareRegisteredPayment(5, "2026-09-22", "2026-09", BigDecimal.ONE, "Bankgiro via Plusgiro", "Kontoinnehavare A", "Utbetald", true),
			new LifecareRegisteredPayment(4, "2026-09-21", "2026-09", BigDecimal.ONE, "Bankgiro via Plusgiro", "Kontoinnehavare A", "Utbetald", false),
			new LifecareRegisteredPayment(3, "2026-08-21", "2026-08", BigDecimal.ONE, "Bankgiro via Plusgiro", "Kontoinnehavare A", "Utbetald", false),
			new LifecareRegisteredPayment(6, null, "", null, "", "", "", false));
	}

	@Test
	void readsTheStatusForTheApplicationMonth() {
		assertThat(toPaymentStatus(REGISTERED, "2026-09", List.of()))
			.isEqualTo(new LifecarePaymentStatus("2026-09", true, "2026-09-21", BigDecimal.ONE, "Utbetald", false));
		assertThat(toPaymentStatus(REGISTERED, "2026-07", List.of()))
			.isEqualTo(new LifecarePaymentStatus("2026-07", false, null, null, null, false));
	}

	/**
	 * EB-26090047: the utbetalning was linked to the October errand but filed under September in Lifecare, and the
	 * status matched on month alone, so it read as not registered.
	 */
	@Test
	void readsALinkedUtbetalningAsRegisteredWhateverMonthItConcerns() {
		assertThat(toPaymentStatus(REGISTERED, "2026-10", List.of("3")))
			.isEqualTo(new LifecarePaymentStatus("2026-10", true, "2026-08-21", BigDecimal.ONE, "Utbetald", false));
	}

	@Test
	void fallsBackToTheMonthWhenTheLinkedUtbetalningIsMakulerad() {
		assertThat(toPaymentStatus(REGISTERED, "2026-09", List.of("5")))
			.isEqualTo(new LifecarePaymentStatus("2026-09", true, "2026-09-21", BigDecimal.ONE, "Utbetald", false));
	}

	@Test
	void sendsTheFormsValuesToTheIntegrator() {
		final var recipient = new LifecarePaymentRecipient("Kontoinnehavare B", "c/o C", "Storgatan 1", "85230", "Sundsvall");
		final var request = new LifecarePaymentRequest(LocalDate.of(2026, 9, 21), BigDecimal.ONE, "2026-09", 14, 2147483646, 1, recipient, "4711", "123", List.of("Rad 1"));

		final var body = toRegisterPaymentRequest(request);

		assertThat(body.getAmount()).isEqualTo(BigDecimal.ONE);
		assertThat(body.getApplicationMonth()).isEqualTo("2026-09");
		assertThat(body.getPaymentDate()).isEqualTo(LocalDate.of(2026, 9, 21));
		assertThat(body.getPaymentMethodCode()).isEqualTo(14);
		assertThat(body.getPayeeId()).isEqualTo(2147483646);
		assertThat(body.getPurpose()).isEqualTo(1);
		assertThat(body.getRecipient()).isEqualTo(new PaymentRecipient().name("Kontoinnehavare B").careOf("c/o C").address("Storgatan 1").zipCode("85230").city("Sundsvall"));
		assertThat(body.getLocalPaymentNumber()).isEqualTo("4711");
		assertThat(body.getInvoiceNumber()).isEqualTo("123");
		assertThat(body.getMessageLines()).containsExactly("Rad 1");
	}

	@Test
	void leavesOutWhatTheFormLeftOut() {
		final var request = new LifecarePaymentRequest(null, BigDecimal.ONE, "2026-09", 14, 2, null, null, null, null, null);

		final var body = toRegisterPaymentRequest(request);

		assertThat(body.getPaymentDate()).isNull();
		assertThat(body.getRecipient()).isNull();
		assertThat(body.getPurpose()).isNull();
		assertThat(body.getMessageLines()).isEmpty();
		assertThat(toRegisterPaymentRequest(payment()).getPayeeId()).isEqualTo(2);
	}
}
