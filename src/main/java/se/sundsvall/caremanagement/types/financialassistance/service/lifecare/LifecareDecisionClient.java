package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import tools.jackson.databind.JsonNode;

/**
 * The underlag for a new beslut, through lifecare-integrator's resources. Every answer carries the personnummer of the
 * persons the beslut concerns: never log one.
 */
@Component
class LifecareDecisionClient {

	/**
	 * The amountType Lifecare's calculation view sends when a beslut is made from a normberäkning: its "Besluta" button
	 * at Resultat, the only one of the three Sundsvall's configuration shows (capture 2026-09-30).
	 */
	static final String AMOUNT_TYPE_TOTAL_SUM = "TotalSum";

	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;

	LifecareDecisionClient(final LifecareIntegratorIntegration lifecareIntegratorIntegration) {
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
	}

	/** The underlag for a new beslut on the insats: the blank beslut, the beslutstyper and the beslutsfattare. */
	JsonNode readProposal(final String errandId, final int serviceId) {
		return lifecareIntegratorIntegration.readDecisionProposal(errandId, serviceId, "", 0);
	}

	/**
	 * When the normberäkning is saved as final, Lifecare fills the blank beslut in with its period and its TotalSum amount,
	 * without sign; otherwise the answer is the same as {@link #readProposal(String, int)}. Lifecare keeps no link between
	 * the
	 * beslut and the normberäkning.
	 */
	JsonNode readProposal(final String errandId, final int serviceId, final int calculationId) {
		return lifecareIntegratorIntegration.readDecisionProposal(errandId, serviceId, AMOUNT_TYPE_TOTAL_SUM, calculationId);
	}
}
