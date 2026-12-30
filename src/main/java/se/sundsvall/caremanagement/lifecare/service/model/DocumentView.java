package se.sundsvall.caremanagement.lifecare.service.model;

public record DocumentView(
	String id,
	String title,
	String date,
	String documentType,
	String ownerId,
	String ownerType) {
}
