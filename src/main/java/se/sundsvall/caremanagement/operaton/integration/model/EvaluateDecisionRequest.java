package se.sundsvall.caremanagement.operaton.integration.model;

import java.util.Map;

public record EvaluateDecisionRequest(Map<String, TypedValue> variables) {
}
