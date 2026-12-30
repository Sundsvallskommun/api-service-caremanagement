package se.sundsvall.caremanagement.core.service;

import org.springframework.data.jpa.domain.Specification;
import se.sundsvall.caremanagement.core.integration.db.model.ErrandEntity;

public interface ErrandNotificationFilter {

	Specification<ErrandEntity> hasUnacknowledgedNotifications(String municipalityId, String namespace, String ownerId);

	Specification<ErrandEntity> hasUnhandledNotifications(String municipalityId, String namespace, String ownerId);
}
