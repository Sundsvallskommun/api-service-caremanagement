package se.sundsvall.caremanagement.notifications.service.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.core.service.event.ErrandAssigned;
import se.sundsvall.caremanagement.notifications.service.NotificationService;

@Component
class ErrandAssignmentNotificationListener {

	private static final Logger LOG = LoggerFactory.getLogger(ErrandAssignmentNotificationListener.class);

	private final NotificationService notificationService;

	ErrandAssignmentNotificationListener(final NotificationService notificationService) {
		this.notificationService = notificationService;
	}

	@ApplicationModuleListener
	void assignOwnerlessNotifications(final ErrandAssigned event) {
		try {
			notificationService.assignUnownedNotifications(event.municipalityId(), event.namespace(), event.errandId(), event.newAssignee());
		} catch (final RuntimeException e) {
			LOG.warn("Failed to assign ownerless notifications for errand {}", event.errandId(), e);
		}
	}
}
