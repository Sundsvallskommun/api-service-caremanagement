package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import java.util.List;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentOptions;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentStatus;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareRegisteredPayment;

import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentMapper.toPaymentOptions;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentMapper.toPaymentStatus;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentMapper.toRegisteredPayments;

@Service
public class ErrandLifecarePaymentService {

	private final LifecareErrandService errandService;
	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;

	ErrandLifecarePaymentService(final LifecareErrandService errandService, final LifecareIntegratorIntegration lifecareIntegratorIntegration) {
		this.errandService = errandService;
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
	}

	public LifecarePaymentOptions paymentOptions(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var serviceId = errand.requireServiceId();
		return toPaymentOptions(lifecareIntegratorIntegration.readPaymentOptions(municipalityId, errand.errandId(), serviceId), errand.applicationMonth().orElse(null));
	}

	/** Lifecare being unreachable is a normal state for a status read, so it answers unavailable rather than failing. */
	public LifecarePaymentStatus paymentStatus(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var month = errand.applicationMonth();
		if (month.isEmpty()) {
			return new LifecarePaymentStatus(null, false, null, null, null, true);
		}
		final var applicationMonth = month.get();
		try {
			final var registered = lifecareIntegratorIntegration.readRegisteredPayments(municipalityId, errand.errandId(), errand.requireServiceId());
			return toPaymentStatus(registered, applicationMonth, errand.paymentIds());
		} catch (final RuntimeException _) {
			return new LifecarePaymentStatus(applicationMonth, false, null, null, null, true);
		}
	}

	public List<LifecareRegisteredPayment> registeredPayments(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var registered = lifecareIntegratorIntegration.readRegisteredPayments(municipalityId, errand.errandId(), errand.requireServiceId());
		return toRegisteredPayments(registered);
	}
}
