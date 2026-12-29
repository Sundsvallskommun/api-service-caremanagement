package se.sundsvall.caremanagement.shared;

public record NotificationRequest(
	String municipalityId,
	String namespace,
	String errandId,
	String ownerId,
	String createdBy,
	String type,
	String subType,
	String description) {}
