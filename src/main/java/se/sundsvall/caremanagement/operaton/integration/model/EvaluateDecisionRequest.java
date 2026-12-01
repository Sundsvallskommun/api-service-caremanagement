package se.sundsvall.caremanagement.operaton.integration.model;

import java.util.Map;

/**
 * Request body for operaton's decision-evaluate endpoint
 * ({@code POST /{municipalityId}/decision-definitions/evaluate?key=...}):
 * the input variables the DMN is evaluated against. careM generates no Operaton models.
 */
public record EvaluateDecisionRequest(Map<String, Object> variables) {
}
