package se.sundsvall.caremanagement.types.financialassistance.service.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.core.service.event.ErrandStatusChanged;
import se.sundsvall.caremanagement.process.service.ProcessEventPublisher;

import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_WITHDRAWN;

@Component
class FinancialAssistanceWithdrawalListener {

	private final ProcessEventPublisher processEventPublisher;

	FinancialAssistanceWithdrawalListener(final ProcessEventPublisher processEventPublisher) {
		this.processEventPublisher = processEventPublisher;
	}

	@ApplicationModuleListener
	void endProcessOnWithdrawal(final ErrandStatusChanged event) {
		if (!STATUS_WITHDRAWN.equals(event.toStatus()) || FinancialAssistanceProcessStarter.processKey(event.typeSlug()).isEmpty()) {
			return;
		}
		processEventPublisher.publishWithdrawal(event.municipalityId(), event.namespace(), event.errandId());
	}
}
