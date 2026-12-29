package se.sundsvall.caremanagement.types.financialassistance.service.event;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.core.service.event.ErrandStatusChanged;
import se.sundsvall.caremanagement.core.spi.ErrandQueryService;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;

import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_NEEDS_MANUAL_REVIEW;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_UNDER_REVIEW;

@Component
class FinancialAssistanceReleaseListener {

	private final FinancialAssistanceRepository financialAssistanceRepository;
	private final ErrandQueryService errandQueryService;
	private final FinancialAssistanceProcessStarter processStarter;

	FinancialAssistanceReleaseListener(final FinancialAssistanceRepository financialAssistanceRepository, final ErrandQueryService errandQueryService,
		final FinancialAssistanceProcessStarter processStarter) {
		this.financialAssistanceRepository = financialAssistanceRepository;
		this.errandQueryService = errandQueryService;
		this.processStarter = processStarter;
	}

	@ApplicationModuleListener
	void startProcessOnRelease(final ErrandStatusChanged event) {
		if (!isReleaseTransition(event)) {
			return;
		}
		errandQueryService.findErrand(event.municipalityId(), event.namespace(), event.errandId())
			.filter(errand -> !StringUtils.hasText(errand.getProcessInstanceId()))
			.flatMap(errand -> financialAssistanceRepository.findByErrandId(event.errandId()))
			.ifPresent(entity -> processStarter.startFor(event.typeSlug(), event.municipalityId(), event.namespace(), event.errandId(), entity));
	}

	// Only this edge: a normal renewal moves RECEIVED → UNDER_REVIEW and must not get a second start.
	private static boolean isReleaseTransition(final ErrandStatusChanged event) {
		return STATUS_NEEDS_MANUAL_REVIEW.equals(event.fromStatus()) && STATUS_UNDER_REVIEW.equals(event.toStatus());
	}
}
