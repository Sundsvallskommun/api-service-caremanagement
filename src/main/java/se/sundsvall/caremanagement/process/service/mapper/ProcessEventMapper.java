package se.sundsvall.caremanagement.process.service.mapper;

import generated.se.sundsvall.pwdrakel.ErrandEvent;
import generated.se.sundsvall.pwdrakel.StartVariables;
import java.time.LocalDate;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessEventOutboxEntity;
import se.sundsvall.caremanagement.process.service.ProcessStartVariables;
import tools.jackson.databind.json.JsonMapper;

import static java.util.Optional.ofNullable;

public final class ProcessEventMapper {

	private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

	private ProcessEventMapper() {}

	/** The row as pw-drakel's event. The row id is the event id, so a row sent twice is recognisable as one event. */
	public static ErrandEvent toErrandEvent(final ProcessEventOutboxEntity row) {
		return new ErrandEvent()
			.eventId(row.getId())
			.eventType(ErrandEvent.EventTypeEnum.fromValue(row.getEventType()))
			.eventSubType(row.getEventSubType())
			.errandId(row.getErrandId())
			.processKey(row.getProcessKey())
			.startAllowed(row.getStartAllowed())
			.startVariables(toStartVariables(row.getStartVariables()))
			.decision(ofNullable(row.getDecision()).map(ErrandEvent.DecisionEnum::fromValue).orElse(null))
			.signalName(row.getSignalName())
			.occurredAt(row.getCreated());
	}

	private static StartVariables toStartVariables(final String json) {
		return ofNullable(json)
			.map(value -> JSON_MAPPER.readValue(value, ProcessStartVariables.class))
			.map(variables -> new StartVariables()
				.applicant(variables.applicant())
				.coApplicant(variables.coApplicant())
				.applicationMonth(variables.applicationMonth())
				.fromDate(ofNullable(variables.fromDate()).map(LocalDate::parse).orElse(null))
				.toDate(ofNullable(variables.toDate()).map(LocalDate::parse).orElse(null)))
			.orElse(null);
	}
}
