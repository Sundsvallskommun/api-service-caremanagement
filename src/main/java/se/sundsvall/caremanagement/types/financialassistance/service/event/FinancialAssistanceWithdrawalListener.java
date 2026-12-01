package se.sundsvall.caremanagement.types.financialassistance.service.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.core.service.event.ErrandStatusChanged;
import se.sundsvall.caremanagement.process.service.ProcessEventPublisher;

import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_WITHDRAWN;

/**
 * Ends the process of a financial assistance errand that is withdrawn. Without it the instance keeps running: it goes
 * on waiting for the decision and its daily loop goes on preparing an errand nobody is going to decide.
 *
 * <p>
 * On a transition to {@code WITHDRAWN} a withdrawal is written to the process event outbox; pw-drakel ends every
 * instance of the errand, and answers an errand with no running process as done. Runs once the status change has
 * committed ({@link ApplicationModuleListener} = after-commit, async, new transaction), so pw-drakel never learns of a
 * withdrawal that was rolled back.
 *
 * <p>
 * Only errands of the financial assistance types are looked at: another type that reaches {@code WITHDRAWN} has no such
 * process.
 */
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
