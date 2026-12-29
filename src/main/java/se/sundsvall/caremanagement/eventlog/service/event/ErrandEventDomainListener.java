package se.sundsvall.caremanagement.eventlog.service.event;

import java.util.Optional;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.core.service.event.ErrandAssigned;
import se.sundsvall.caremanagement.core.service.event.ErrandCreated;
import se.sundsvall.caremanagement.core.service.event.ErrandDeleted;
import se.sundsvall.caremanagement.core.service.event.ErrandEvent;
import se.sundsvall.caremanagement.core.service.event.ErrandStatusChanged;
import se.sundsvall.caremanagement.eventlog.integration.db.model.ErrandEventEntity;
import se.sundsvall.caremanagement.eventlog.service.ErrandEventService;

@Component
class ErrandEventDomainListener {

	static final String SOURCE = "EVENT";
	static final String SYSTEM_ACTOR = "system";

	private final ErrandEventService service;

	ErrandEventDomainListener(final ErrandEventService service) {
		this.service = service;
	}

	@ApplicationModuleListener
	void recordErrandEvent(final ErrandEvent event) {
		final var entity = base(event);

		switch (event) {
			case final ErrandCreated created -> service.recordDomainEvent(entity
				.withAction("CREATE")
				.withTarget("errand")
				.withDescription("Ärende skapat")
				.withActor(actorOr(created.reporterUserId())));
			case final ErrandStatusChanged changed -> service.recordDomainEvent(entity
				.withAction("UPDATE")
				.withTarget("status")
				.withDescription("Status " + changed.fromStatus() + " → " + changed.toStatus())
				.withActor(actorOr(changed.changedBy())));
			case final ErrandAssigned assigned -> service.recordDomainEvent(entity
				.withAction("UPDATE")
				.withTarget("assignment")
				.withDescription("Tilldelad " + Optional.ofNullable(assigned.previousAssignee()).orElse("ingen") + " → " + Optional.ofNullable(assigned.newAssignee()).orElse("ingen"))
				.withActor(actorOr(assigned.changedBy())));
			// The log lives exactly as long as the errand, so a deletion disposes it instead of appending a row.
			case final ErrandDeleted deleted -> service.deleteForErrand(deleted.municipalityId(), deleted.namespace(), deleted.errandId());
		}
	}

	private static ErrandEventEntity base(final ErrandEvent event) {
		return ErrandEventEntity.create()
			.withErrandId(event.errandId())
			.withMunicipalityId(event.municipalityId())
			.withNamespace(event.namespace())
			.withSource(SOURCE)
			.withCreated(event.timestamp());
	}

	private static String actorOr(final String actor) {
		return Optional.ofNullable(actor)
			.filter(value -> !value.isBlank())
			.orElse(SYSTEM_ACTOR);
	}
}
