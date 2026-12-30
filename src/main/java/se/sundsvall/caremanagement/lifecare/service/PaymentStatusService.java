package se.sundsvall.caremanagement.lifecare.service;

import generated.se.sundsvall.lifecareintegrator.Payment;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;

import static java.util.stream.Collectors.toMap;
import static org.springframework.util.StringUtils.hasText;
import static se.sundsvall.caremanagement.lifecare.service.mapper.MapperUtil.toText;

@Service
public class PaymentStatusService {

	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;

	public PaymentStatusService(final LifecareIntegratorIntegration lifecareIntegratorIntegration) {
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
	}

	// Matches any of the person's payments for the month, another errand's included. The window starts a month early:
	// payments are typically made late in the preceding month.
	public PaymentStatus read(final String municipalityId, final String errandId, final String applicantPartyId, final YearMonth applicationMonth) {
		final var monthKey = applicationMonth.toString();
		return payments(municipalityId, errandId, applicantPartyId, applicationMonth.minusMonths(1).atDay(1), applicationMonth.atEndOfMonth()).stream()
			.filter(payment -> payment.getPayDate() != null)
			.filter(payment -> hasText(payment.getConcernedMonth()) && payment.getConcernedMonth().contains(monthKey))
			.findFirst()
			.map(payment -> new PaymentStatus(true, toText(payment.getPayDate())))
			.orElseGet(() -> new PaymentStatus(false, null));
	}

	public Map<String, String> paidPaymentDates(final String municipalityId, final String errandId, final String applicantPartyId, final LocalDate from, final LocalDate to) {
		return payments(municipalityId, errandId, applicantPartyId, from, to).stream()
			.filter(payment -> payment.getId() != null && payment.getPayDate() != null)
			.collect(toMap(payment -> String.valueOf(payment.getId()), payment -> toText(payment.getPayDate()), (first, second) -> first));
	}

	public List<LifecarePayment> registeredPayments(final String municipalityId, final String errandId, final String applicantPartyId, final LocalDate from, final LocalDate to) {
		return payments(municipalityId, errandId, applicantPartyId, from, to).stream()
			.filter(payment -> payment.getId() != null)
			.map(payment -> new LifecarePayment(String.valueOf(payment.getId()), payment.getServiceId(), payment.getConcernedMonth(), toText(payment.getPayDate())))
			.toList();
	}

	private List<Payment> payments(final String municipalityId, final String errandId, final String applicantPartyId, final LocalDate from, final LocalDate to) {
		return lifecareIntegratorIntegration.getPayments(municipalityId, errandId, applicantPartyId, from, to);
	}
}
