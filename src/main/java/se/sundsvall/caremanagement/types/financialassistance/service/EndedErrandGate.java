package se.sundsvall.caremanagement.types.financialassistance.service;

import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.core.api.model.Errand;
import se.sundsvall.caremanagement.core.spi.ErrandQueryService;

import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.TERMINAL_STATUSES;

@Component
public class EndedErrandGate {

	private final ErrandQueryService errandQueryService;

	EndedErrandGate(final ErrandQueryService errandQueryService) {
		this.errandQueryService = errandQueryService;
	}

	// Outside the caller's transaction: a read inside it, before the Lifecare service id is stored in a transaction of
	// its own, would fix a snapshot older than that write, and MariaDB then refuses the caller's later write (1020).
	@Transactional(propagation = NOT_SUPPORTED)
	public Optional<String> endedStatus(final String municipalityId, final String namespace, final String errandId) {
		return errandQueryService.findErrand(municipalityId, namespace, errandId)
			.map(Errand::getStatus)
			.filter(TERMINAL_STATUSES::contains);
	}
}
