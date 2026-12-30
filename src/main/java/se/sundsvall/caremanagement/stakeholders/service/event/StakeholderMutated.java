package se.sundsvall.caremanagement.stakeholders.service.event;

public record StakeholderMutated(
	String municipalityId,
	String namespace,
	String errandId) {}
