package se.sundsvall.caremanagement.operaton.integration;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.util.List;
import java.util.Map;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import se.sundsvall.caremanagement.operaton.integration.configuration.OperatonConfiguration;
import se.sundsvall.caremanagement.operaton.integration.model.EvaluateDecisionRequest;
import se.sundsvall.caremanagement.operaton.integration.model.TypedValue;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static se.sundsvall.caremanagement.operaton.integration.configuration.OperatonConfiguration.CLIENT_ID;

@FeignClient(name = CLIENT_ID, url = "${integration.operaton.url}", configuration = OperatonConfiguration.class)
@CircuitBreaker(name = CLIENT_ID)
public interface OperatonClient {

	/**
	 * Evaluates the latest version of a DMN decision deployed without a tenant.
	 *
	 * @param  key     the decision definition key (e.g. {@code Decision_utgiftRegelverk})
	 * @param  request the typed input variables
	 * @return         one map of output name to typed value per matched rule
	 */
	@PostMapping(path = "/engine-rest/decision-definition/key/{key}/evaluate", produces = APPLICATION_JSON_VALUE, consumes = APPLICATION_JSON_VALUE)
	List<Map<String, TypedValue>> evaluateDecision(@PathVariable final String key, @RequestBody final EvaluateDecisionRequest request);

	/**
	 * Evaluates the latest version of a DMN decision deployed under the tenant.
	 *
	 * @param  key      the decision definition key
	 * @param  tenantId the tenant the decision is deployed under
	 * @param  request  the typed input variables
	 * @return          one map of output name to typed value per matched rule
	 */
	@PostMapping(path = "/engine-rest/decision-definition/key/{key}/tenant-id/{tenantId}/evaluate", produces = APPLICATION_JSON_VALUE, consumes = APPLICATION_JSON_VALUE)
	List<Map<String, TypedValue>> evaluateDecisionForTenant(@PathVariable final String key, @PathVariable final String tenantId, @RequestBody final EvaluateDecisionRequest request);
}
