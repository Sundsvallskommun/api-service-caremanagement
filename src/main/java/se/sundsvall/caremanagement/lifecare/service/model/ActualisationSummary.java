package se.sundsvall.caremanagement.lifecare.service.model;

public record ActualisationSummary(
	Integer id,
	String type,
	String name,
	String date,
	String reason,
	String regards,
	String fromWho,
	String caseworker,
	String organization,
	String status,
	Integer investigationId,
	Integer serviceId,
	Integer decisionId) {
}
