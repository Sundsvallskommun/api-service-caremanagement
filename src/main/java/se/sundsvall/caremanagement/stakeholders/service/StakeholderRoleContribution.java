package se.sundsvall.caremanagement.stakeholders.service;

import java.util.Set;
import se.sundsvall.caremanagement.stakeholders.api.model.RoleDefinition;

public record StakeholderRoleContribution(
	String typeSlug,
	Set<RoleDefinition> roles) {
	public StakeholderRoleContribution {
		if (typeSlug == null || typeSlug.isBlank()) {
			throw new IllegalArgumentException("typeSlug must not be blank");
		}
		roles = Set.copyOf(roles);
	}
}
