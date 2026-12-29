package se.sundsvall.caremanagement.stakeholders.service.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.core.service.event.ErrandDeleted;
import se.sundsvall.caremanagement.stakeholders.integration.db.StakeholderRepository;

@Component
class StakeholderErrandDeletedListener {

	private final StakeholderRepository stakeholderRepository;

	StakeholderErrandDeletedListener(final StakeholderRepository stakeholderRepository) {
		this.stakeholderRepository = stakeholderRepository;
	}

	@ApplicationModuleListener
	void deleteStakeholdersForErrand(final ErrandDeleted event) {
		stakeholderRepository.deleteByErrandId(event.errandId());
	}
}
