package se.sundsvall.caremanagement.process.service.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.core.service.event.ErrandDeleted;
import se.sundsvall.caremanagement.process.integration.db.ProcessEventOutboxRepository;
import se.sundsvall.caremanagement.process.service.ProcessEventPublisher;

import static se.sundsvall.caremanagement.process.service.ProcessEventPublisher.EVENT_TYPE_CREATE;

/**
 * Tells pw-drakel that an errand is gone. Rows still waiting for the errand are dropped, and a deletion is written only
 * when pw-drakel has taken a process start for it.
 */
@Component
class ProcessErrandDeletedListener {

	private final ProcessEventOutboxRepository outboxRepository;
	private final ProcessEventPublisher processEventPublisher;

	ProcessErrandDeletedListener(final ProcessEventOutboxRepository outboxRepository, final ProcessEventPublisher processEventPublisher) {
		this.outboxRepository = outboxRepository;
		this.processEventPublisher = processEventPublisher;
	}

	@ApplicationModuleListener
	void reportDeletion(final ErrandDeleted event) {
		outboxRepository.deleteByErrandIdAndDeliveredAtIsNull(event.errandId());
		if (outboxRepository.existsByErrandIdAndEventTypeAndDeliveredAtIsNotNull(event.errandId(), EVENT_TYPE_CREATE)) {
			processEventPublisher.publishDeletion(event.municipalityId(), event.namespace(), event.errandId());
		}
	}
}
