package se.sundsvall.caremanagement.permit.service.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.core.service.event.ErrandDeleted;
import se.sundsvall.caremanagement.permit.integration.db.PermitRepository;

@Component
class PermitErrandDeletedListener {

	private final PermitRepository permitRepository;

	PermitErrandDeletedListener(final PermitRepository permitRepository) {
		this.permitRepository = permitRepository;
	}

	@ApplicationModuleListener
	void deletePermitsForErrand(final ErrandDeleted event) {
		permitRepository.deleteByErrandId(event.errandId());
	}
}
