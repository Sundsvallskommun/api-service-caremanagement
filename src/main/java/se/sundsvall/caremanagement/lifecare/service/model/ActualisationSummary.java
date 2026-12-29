package se.sundsvall.caremanagement.lifecare.service.model;

/**
 * A single Lifecare FamilyCare actualisation (case intake) as listed for a person — the read-side counterpart of the
 * write-back the financial assistance intake performs. The {@code date} is an ISO {@code yyyy-MM-dd} string (the
 * listing is for display/selection only).
 */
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
