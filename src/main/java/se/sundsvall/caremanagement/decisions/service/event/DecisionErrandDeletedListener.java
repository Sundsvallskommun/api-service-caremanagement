package se.sundsvall.caremanagement.decisions.service.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.core.service.event.ErrandDeleted;
import se.sundsvall.caremanagement.decisions.integration.db.DecisionRepository;

@Component
class DecisionErrandDeletedListener {

	private final DecisionRepository decisionRepository;

	DecisionErrandDeletedListener(final DecisionRepository decisionRepository) {
		this.decisionRepository = decisionRepository;
	}

	@ApplicationModuleListener
	void deleteDecisionsForErrand(final ErrandDeleted event) {
		decisionRepository.deleteByErrandId(event.errandId());
	}
}
