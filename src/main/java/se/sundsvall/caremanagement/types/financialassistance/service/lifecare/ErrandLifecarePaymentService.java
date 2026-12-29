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

/**
 * The utbetalningar, betalsätt and betalningsmottagare of an errand's insats, read from Lifecare, the
 * register of record for all of them. careM keeps none of it.
 */
@Service
public class ErrandLifecarePaymentService {

	private final LifecareErrandService errandService;
	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;

	ErrandLifecarePaymentService(final LifecareErrandService errandService, final LifecareIntegratorIntegration lifecareIntegratorIntegration) {
		this.errandService = errandService;
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
	}

	/**
	 * Everything the utbetalning form needs: betalsätt, payees, konteringsrader, saldon, the months it may concern, and a
	 * proposal to start from.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the options
	 */
	public LifecarePaymentOptions paymentOptions(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var serviceId = errand.requireServiceId();
		return toPaymentOptions(lifecareIntegratorIntegration.readPaymentOptions(municipalityId, errand.errandId(), serviceId), errand.applicationMonth().orElse(null));
	}

	/**
	 * Whether the errand's utbetalning has been registered: one linked to the errand, or else one for its application
	 * month. Unavailable, rather than failing,
	 * when the errand has no application month, or the insats or Lifecare cannot be read: Lifecare being unreachable is
	 * a normal state for a status read.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the status
	 */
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

	/**
	 * The utbetalningar registered on the insats: what has actually been paid, or is on its way.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the utbetalningar, newest payment date first
	 */
	public List<LifecareRegisteredPayment> registeredPayments(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var registered = lifecareIntegratorIntegration.readRegisteredPayments(municipalityId, errand.errandId(), errand.requireServiceId());
		return toRegisteredPayments(registered);
	}
}
