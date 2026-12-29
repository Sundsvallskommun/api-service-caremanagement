package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.Payee;
import generated.se.sundsvall.lifecareintegrator.PaymentBalance;
import generated.se.sundsvall.lifecareintegrator.PaymentConcernMonth;
import generated.se.sundsvall.lifecareintegrator.PaymentMethod;
import generated.se.sundsvall.lifecareintegrator.PaymentOptions;
import generated.se.sundsvall.lifecareintegrator.PaymentPosting;
import generated.se.sundsvall.lifecareintegrator.PaymentProposal;
import generated.se.sundsvall.lifecareintegrator.PaymentRecipient;
import generated.se.sundsvall.lifecareintegrator.RegisterPaymentRequest;
import generated.se.sundsvall.lifecareintegrator.RegisteredPayment;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePayee;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentBalance;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentConcernMonth;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentMethod;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentOptions;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentPosting;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentProposal;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentRecipient;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentStatus;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareRegisteredPayment;

/**
 * Maps lifecare-integrator's utbetalning answers onto careM's API models, and the form's values onto its request.
 */
final class LifecarePaymentMapper {

	/** Lifecare's sentinel payee Adress (Int32.MaxValue - 1): pays to the client's registered address. */
	static final int ADDRESS_PAYEE_ID = 2147483646;

	private static final Comparator<RegisteredPayment> NEWEST_PAY_DATE_FIRST = Comparator.comparing((final RegisteredPayment payment) -> Objects.toString(payment.getPayDate(), "")).reversed();

	private LifecarePaymentMapper() {}

	/**
	 * Everything the utbetalning form needs, out of what lifecare-integrator offers on the insats.
	 *
	 * @param  options          the integrator's payment options
	 * @param  applicationMonth the errand's month, yyyy-MM; null when the errand has none
	 * @return                  the options
	 */
	static LifecarePaymentOptions toPaymentOptions(final PaymentOptions options, final String applicationMonth) {
		final var concernMonths = orEmpty(options.getConcernMonths());
		return new LifecarePaymentOptions(
			orEmpty(options.getPaymentMethods()).stream().map(LifecarePaymentMapper::toPaymentMethod).toList(),
			orEmpty(options.getPayees()).stream().map(LifecarePaymentMapper::toPayee).toList(),
			orEmpty(options.getPostings()).stream().map(LifecarePaymentMapper::toPosting).toList(),
			orEmpty(options.getBalances()).stream().map(LifecarePaymentMapper::toBalance).toList(),
			concernMonths.stream().map(month -> new LifecarePaymentConcernMonth(month.getMonth(), month.getLabel())).toList(),
			toPaymentProposal(options.getProposal(), concernMonths, applicationMonth));
	}

	static LifecarePayee toPayee(final Payee payee) {
		return new LifecarePayee(
			payee.getId(),
			orBlank(payee.getLabel()),
			orBlank(payee.getName()),
			payee.getPaymentMethodCode(),
			orBlank(payee.getPaymentMethod()),
			orBlank(payee.getClearing()),
			orBlank(payee.getAccountNumber()),
			orBlank(payee.getStreetAddress()),
			orBlank(payee.getCareOfAddress()),
			orBlank(payee.getPostalCode()),
			orBlank(payee.getPostalAddress()),
			Objects.equals(payee.getId(), ADDRESS_PAYEE_ID));
	}

	/**
	 * The insats's utbetalningar, newest payment date first.
	 *
	 * @param  registered the integrator's registered payments
	 * @return            the utbetalningar
	 */
	static List<LifecareRegisteredPayment> toRegisteredPayments(final List<RegisteredPayment> registered) {
		return registered.stream()
			.sorted(NEWEST_PAY_DATE_FIRST)
			.map(payment -> new LifecareRegisteredPayment(
				payment.getId(),
				payment.getPayDate(),
				orBlank(payment.getConcernedMonth()),
				payment.getAmount(),
				orBlank(payment.getPaymentMethod()),
				orBlank(payment.getRecipient()),
				orBlank(payment.getStatus()),
				isCancelled(payment)))
			.toList();
	}

	/**
	 * The status for the application month: effectuated when a standing utbetalning linked to the errand exists, or
	 * otherwise when a standing utbetalning on the insats concerns the month. A linked utbetalning is the errand's own
	 * statement of which payment is its, so it counts whatever month Lifecare files it under - the same rule the
	 * process's effectuation check applies.
	 *
	 * @param  registered       the integrator's registered payments
	 * @param  applicationMonth the month, yyyy-MM
	 * @param  linkedPaymentIds the Lifecare payment ids linked to the errand, never null
	 * @return                  the status
	 */
	static LifecarePaymentStatus toPaymentStatus(final List<RegisteredPayment> registered, final String applicationMonth, final List<String> linkedPaymentIds) {
		final var linked = registered.stream()
			.filter(payment -> linkedPaymentIds.contains(Objects.toString(payment.getId(), "")))
			.toList();
		final var ofMonth = registered.stream()
			.filter(payment -> applicationMonth.equals(payment.getConcernedMonth()))
			.toList();
		return latestStanding(linked).or(() -> latestStanding(ofMonth))
			.map(payment -> new LifecarePaymentStatus(applicationMonth, true, payment.getPayDate(), payment.getAmount(), payment.getStatus(), false))
			.orElseGet(() -> new LifecarePaymentStatus(applicationMonth, false, null, null, null, false));
	}

	/**
	 * The form's starting point: the integrator's proposal, with the errand's application month when Lifecare offers it
	 * (else Lifecare's first open month).
	 */
	static LifecarePaymentProposal toPaymentProposal(final PaymentProposal proposal, final List<PaymentConcernMonth> concernMonths, final String applicationMonth) {
		// Lifecare lists its open months oldest first, so the first one is usually the month before the one applied for -
		// a payment filed there is not found as the errand's (EB-26090047).
		final var offered = concernMonths.stream().map(PaymentConcernMonth::getMonth).toList();
		final var concernedMonth = offered.stream()
			.filter(month -> month.equals(applicationMonth))
			.findFirst()
			.or(() -> offered.stream().findFirst())
			.orElse(null);
		final var given = Optional.ofNullable(proposal);
		return new LifecarePaymentProposal(
			given.map(PaymentProposal::getPaymentDate).orElse(null),
			concernedMonth,
			given.map(PaymentProposal::getAmount).orElse(null),
			given.map(PaymentProposal::getPayeeId).orElse(null));
	}

	static RegisterPaymentRequest toRegisterPaymentRequest(final LifecarePaymentRequest request) {
		return new RegisterPaymentRequest()
			.amount(request.amount())
			.applicationMonth(request.applicationMonth())
			.paymentDate(Optional.ofNullable(request.paymentDate()).map(LocalDate::parse).orElse(null))
			.paymentMethodCode(request.paymentMethodCode())
			.payeeId(request.payeeId())
			.purpose(request.purpose())
			.recipient(Optional.ofNullable(request.recipient()).map(LifecarePaymentMapper::toPaymentRecipient).orElse(null))
			.localPaymentNumber(request.localPaymentNumber())
			.invoiceNumber(request.invoiceNumber())
			.messageLines(Optional.ofNullable(request.messageLines()).orElse(List.of()));
	}

	/** Makulerad: the integrator says so. */
	static boolean isCancelled(final RegisteredPayment payment) {
		return Boolean.TRUE.equals(payment.getCancelled());
	}

	/** The most recent utbetalning that still stands (not makulerad). */
	private static Optional<RegisteredPayment> latestStanding(final List<RegisteredPayment> registered) {
		return registered.stream()
			.filter(payment -> !isCancelled(payment))
			.sorted(NEWEST_PAY_DATE_FIRST)
			.findFirst();
	}

	private static PaymentRecipient toPaymentRecipient(final LifecarePaymentRecipient recipient) {
		return new PaymentRecipient()
			.name(recipient.name())
			.careOf(recipient.careOf())
			.address(recipient.address())
			.zipCode(recipient.zipCode())
			.city(recipient.city());
	}

	private static LifecarePaymentMethod toPaymentMethod(final PaymentMethod method) {
		return new LifecarePaymentMethod(method.getCode(), method.getName(), Boolean.TRUE.equals(method.getLocalNumberEnabled()), Boolean.TRUE.equals(method.getLocalNumberMandatory()));
	}

	private static LifecarePaymentPosting toPosting(final PaymentPosting posting) {
		return new LifecarePaymentPosting(posting.getPurpose(), orBlank(posting.getText()));
	}

	private static LifecarePaymentBalance toBalance(final PaymentBalance balance) {
		return new LifecarePaymentBalance(orBlank(balance.getName()).trim(), balance.getApprovedAmount(), balance.getBookedAmount(), balance.getBalanceAmount());
	}

	private static String orBlank(final String value) {
		return Objects.toString(value, "");
	}

	private static <T> List<T> orEmpty(final List<T> values) {
		return Optional.ofNullable(values).orElse(List.of());
	}
}
