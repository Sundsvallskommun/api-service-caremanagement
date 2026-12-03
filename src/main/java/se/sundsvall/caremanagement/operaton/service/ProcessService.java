package se.sundsvall.caremanagement.operaton.service;

import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.operaton.integration.OperatonClient;
import se.sundsvall.caremanagement.operaton.integration.model.EvaluateDecisionRequest;
import se.sundsvall.caremanagement.operaton.integration.model.EvaluateDecisionResponse;

import static java.util.Optional.ofNullable;

/**
 * Evaluates DMN decisions in Operaton for the type modules.
 */
@Service
public class ProcessService {

	private final OperatonClient operatonClient;

	ProcessService(final OperatonClient operatonClient) {
		this.operatonClient = operatonClient;
	}

	/**
	 * Evaluate a deployed DMN decision in the engine and return its result rows (one map of output name → value per
	 * matched rule). Used by type modules to run modeler-editable rules — e.g. the calculation expense cap — without
	 * reaching into the Operaton REST client directly. Returns an empty list when the decision produces no rows.
	 */
	public List<Map<String, Object>> evaluateDecision(final String municipalityId, final String decisionKey, final Map<String, Object> variables) {
		final var response = operatonClient.evaluateDecision(municipalityId, decisionKey, new EvaluateDecisionRequest(ofNullable(variables).orElseGet(Map::of)));
		return ofNullable(response).map(EvaluateDecisionResponse::results).orElseGet(List::of);
	}
}
