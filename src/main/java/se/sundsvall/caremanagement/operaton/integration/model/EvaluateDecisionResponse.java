package se.sundsvall.caremanagement.operaton.integration.model;

import java.util.List;
import java.util.Map;

/**
 * Response body from operaton's decision-evaluate endpoint — the DMN result rows, one map per matched rule (output name
 * → value). careM generates no Operaton models.
 */
public record EvaluateDecisionResponse(List<Map<String, Object>> results) {
}
