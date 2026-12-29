package se.sundsvall.caremanagement.operaton.integration.model;

import java.util.Map;

/**
 * Request body of Operaton's decision evaluate: the typed input variables the DMN is evaluated against. careM generates
 * no Operaton models.
 */
public record EvaluateDecisionRequest(Map<String, TypedValue> variables) {
}
