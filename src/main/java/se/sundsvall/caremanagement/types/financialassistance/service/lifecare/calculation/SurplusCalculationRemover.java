package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;

@Component
public class SurplusCalculationRemover {

	private static final Logger LOG = LoggerFactory.getLogger(SurplusCalculationRemover.class);

	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;

	SurplusCalculationRemover(final LifecareIntegratorIntegration lifecareIntegratorIntegration) {
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
	}

	/** FamilyCare has no delete, so this goes through lifecare-integrator's untyped Lifecare pass-through. */
	public boolean remove(final String municipalityId, final String errandId, final int calculationId) {
		try {
			lifecareIntegratorIntegration.deleteCalculation(municipalityId, errandId, calculationId);
			LOG.info("Removed the surplus normberäkning {} from Lifecare", calculationId);
			return true;
		} catch (final RuntimeException e) {
			// The exception type only: Lifecare's error detail may echo the calculation.
			LOG.warn("Could not remove the surplus normberäkning {} from Lifecare ({}); it is left there unlinked", calculationId, e.getClass().getSimpleName());
			return false;
		}
	}
}
