package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareSectionStatus;

import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

@Service
public class LifecareSectionStatusService {

	private static final Logger LOG = LoggerFactory.getLogger(LifecareSectionStatusService.class);

	private final LifecareErrandService errandService;
	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;

	LifecareSectionStatusService(final LifecareErrandService errandService, final LifecareIntegratorIntegration lifecareIntegratorIntegration) {
		this.errandService = errandService;
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
	}

	public LifecareSectionStatus read(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return new LifecareSectionStatus(calculationFinalized(errand), errand.decision().isPresent(), paymentRegistered(errand));
	}

	private boolean calculationFinalized(final LifecareErrand errand) {
		if (errand.serviceId() == null || errand.calculationId() == null) {
			return false;
		}
		try {
			return lifecareIntegratorIntegration.readLatestNormCalculations(errand.municipalityId(), errand.errandId(), errand.serviceId()).stream()
				.anyMatch(calculation -> Objects.equals(calculation.getCalculationId(), errand.calculationId()) && Boolean.TRUE.equals(calculation.getFinalized()));
		} catch (final RuntimeException e) {
			LOG.warn("Could not read whether the beräkning of errand {} is slutlig in Lifecare ({})", sanitizeForLogging(errand.errandId()), e.getClass().getSimpleName());
			return false;
		}
	}

	private boolean paymentRegistered(final LifecareErrand errand) {
		final var month = errand.applicationMonth();
		if (month.isEmpty() || errand.serviceId() == null) {
			return false;
		}
		try {
			final var registered = lifecareIntegratorIntegration.readRegisteredPayments(errand.municipalityId(), errand.errandId(), errand.serviceId());
			return LifecarePaymentMapper.toPaymentStatus(registered, month.get(), errand.paymentIds()).effectuated();
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the utbetalningar of errand {} in Lifecare ({})", sanitizeForLogging(errand.errandId()), e.getClass().getSimpleName());
			return false;
		}
	}
}
