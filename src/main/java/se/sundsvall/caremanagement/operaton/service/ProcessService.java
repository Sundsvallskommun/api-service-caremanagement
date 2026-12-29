package se.sundsvall.caremanagement.operaton.service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.operaton.integration.OperatonClient;
import se.sundsvall.caremanagement.operaton.integration.configuration.OperatonProperties;
import se.sundsvall.caremanagement.operaton.integration.model.EvaluateDecisionRequest;
import se.sundsvall.caremanagement.operaton.integration.model.TypedValue;

import static java.util.Optional.ofNullable;
import static org.springframework.util.StringUtils.hasText;

/**
 * Evaluates DMN decisions in Operaton for the type modules.
 */
@Service
public class ProcessService {

	private final OperatonClient operatonClient;
	private final OperatonProperties operatonProperties;

	ProcessService(final OperatonClient operatonClient, final OperatonProperties operatonProperties) {
		this.operatonClient = operatonClient;
		this.operatonProperties = operatonProperties;
	}

	/**
	 * Evaluate a deployed DMN decision in the engine and return its result rows (one map of output name → value per
	 * matched rule). Used by type modules to run modeler-editable rules — e.g. the calculation expense cap — without
	 * reaching into the Operaton REST client directly. Returns an empty list when the decision produces no rows. Operaton
	 * has no municipality of its own, so
	 * municipalityId does not choose the table.
	 */
	public List<Map<String, Object>> evaluateDecision(final String municipalityId, final String decisionKey, final Map<String, Object> variables) {
		final var request = new EvaluateDecisionRequest(toTypedValues(ofNullable(variables).orElseGet(Map::of)));
		return ofNullable(evaluate(decisionKey, request)).orElseGet(List::of).stream()
			.map(ProcessService::toValues)
			.toList();
	}

	private List<Map<String, TypedValue>> evaluate(final String decisionKey, final EvaluateDecisionRequest request) {
		if (hasText(operatonProperties.tenantId())) {
			return operatonClient.evaluateDecisionForTenant(decisionKey, operatonProperties.tenantId(), request);
		}
		return operatonClient.evaluateDecision(decisionKey, request);
	}

	private static Map<String, TypedValue> toTypedValues(final Map<String, Object> variables) {
		final var typed = new LinkedHashMap<String, TypedValue>();
		variables.forEach((name, value) -> typed.put(name, toTypedValue(value)));
		return typed;
	}

	private static TypedValue toTypedValue(final Object value) {
		return switch (value) {
			case null -> new TypedValue(null, "Null");
			case String string -> new TypedValue(string, "String");
			case Boolean bool -> new TypedValue(bool, "Boolean");
			case Integer integer -> new TypedValue(integer, "Integer");
			case Long longValue -> new TypedValue(longValue, "Long");
			case BigDecimal decimal -> new TypedValue(decimal.doubleValue(), "Double");
			case Double doubleValue -> new TypedValue(doubleValue, "Double");
			default -> throw new IllegalArgumentException("No Operaton type for " + value.getClass().getName());
		};
	}

	// A HashMap, since an output without a value is kept as null.
	private static Map<String, Object> toValues(final Map<String, TypedValue> row) {
		final var values = new HashMap<String, Object>();
		row.forEach((name, typed) -> values.put(name, ofNullable(typed).map(TypedValue::value).orElse(null)));
		return values;
	}
}
