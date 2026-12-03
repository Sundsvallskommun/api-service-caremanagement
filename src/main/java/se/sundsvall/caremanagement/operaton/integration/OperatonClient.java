package se.sundsvall.caremanagement.operaton.integration;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import se.sundsvall.caremanagement.operaton.integration.configuration.OperatonConfiguration;
import se.sundsvall.caremanagement.operaton.integration.model.EvaluateDecisionRequest;
import se.sundsvall.caremanagement.operaton.integration.model.EvaluateDecisionResponse;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static se.sundsvall.caremanagement.operaton.integration.configuration.OperatonConfiguration.CLIENT_ID;

@FeignClient(name = CLIENT_ID, url = "${integration.operaton.url}", configuration = OperatonConfiguration.class)
@CircuitBreaker(name = CLIENT_ID)
public interface OperatonClient {

	/**
	 * Evaluate a deployed DMN decision in the engine and return its result rows — used to run the (modeler-editable)
	 * calculation rules, e.g. the expense cap decision, from caremanagement.
	 *
	 * @param  municipalityId the id of the municipality
	 * @param  key            the decision definition key (e.g. {@code Decision_utgiftRegelverk})
	 * @param  request        the input variables to evaluate the decision against
	 * @return                the decision result rows (one map of output name → value per matched rule)
	 */
	@PostMapping(path = "/{municipalityId}/decision-definitions/evaluate", produces = APPLICATION_JSON_VALUE, consumes = APPLICATION_JSON_VALUE)
	EvaluateDecisionResponse evaluateDecision(
		@PathVariable final String municipalityId,
		@RequestParam final String key,
		@RequestBody final EvaluateDecisionRequest request);
}
