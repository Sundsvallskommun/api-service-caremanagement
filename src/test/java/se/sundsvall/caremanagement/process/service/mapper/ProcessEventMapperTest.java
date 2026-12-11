package se.sundsvall.caremanagement.process.service.mapper;

import generated.se.sundsvall.pwdrakel.ErrandEvent;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessEventOutboxEntity;

import static org.assertj.core.api.Assertions.assertThat;

class ProcessEventMapperTest {

	private static final OffsetDateTime CREATED = OffsetDateTime.parse("2026-12-01T10:00:00+01:00");

	@Test
	void toErrandEventForStart() {
		final var row = ProcessEventOutboxEntity.create()
			.withId("row-id")
			.withErrandId("errand-id")
			.withEventType("CREATE")
			.withEventSubType("ERRAND")
			.withProcessKey("rakel-ekonomiskt-bistand-ateransokan")
			.withStartAllowed(true)
			.withStartVariables("{\"applicant\":\"a\",\"coApplicant\":\"c\",\"applicationMonth\":\"2026-12\",\"fromDate\":\"2026-10-01\",\"toDate\":\"2026-12-31\"}")
			.withCreated(CREATED);

		final var event = ProcessEventMapper.toErrandEvent(row);

		assertThat(event.getEventId()).isEqualTo("row-id");
		assertThat(event.getErrandId()).isEqualTo("errand-id");
		assertThat(event.getEventType()).isEqualTo(ErrandEvent.EventTypeEnum.CREATE);
		assertThat(event.getEventSubType()).isEqualTo("ERRAND");
		assertThat(event.getProcessKey()).isEqualTo("rakel-ekonomiskt-bistand-ateransokan");
		assertThat(event.getStartAllowed()).isTrue();
		assertThat(event.getOccurredAt()).isEqualTo(CREATED);
		assertThat(event.getDecision()).isNull();
		assertThat(event.getStartVariables()).satisfies(variables -> {
			assertThat(variables.getApplicant()).isEqualTo("a");
			assertThat(variables.getCoApplicant()).isEqualTo("c");
			assertThat(variables.getApplicationMonth()).isEqualTo("2026-12");
			assertThat(variables.getFromDate()).isEqualTo(LocalDate.of(2026, 10, 1));
			assertThat(variables.getToDate()).isEqualTo(LocalDate.of(2026, 12, 31));
		});
	}

	@Test
	void toErrandEventForStartWithoutDates() {
		final var row = ProcessEventOutboxEntity.create()
			.withEventType("CREATE")
			.withStartVariables("{\"applicant\":\"a\"}");

		final var variables = ProcessEventMapper.toErrandEvent(row).getStartVariables();

		assertThat(variables.getApplicant()).isEqualTo("a");
		assertThat(variables.getCoApplicant()).isNull();
		assertThat(variables.getFromDate()).isNull();
		assertThat(variables.getToDate()).isNull();
	}

	@Test
	void toErrandEventForDecision() {
		final var row = ProcessEventOutboxEntity.create()
			.withEventType("UPDATE")
			.withEventSubType("DECISION")
			.withDecision("REJECTED")
			.withStartAllowed(false);

		final var event = ProcessEventMapper.toErrandEvent(row);

		assertThat(event.getEventType()).isEqualTo(ErrandEvent.EventTypeEnum.UPDATE);
		assertThat(event.getDecision()).isEqualTo(ErrandEvent.DecisionEnum.REJECTED);
		assertThat(event.getStartAllowed()).isFalse();
		assertThat(event.getStartVariables()).isNull();
	}

	@Test
	void toErrandEventForRetry() {
		final var row = ProcessEventOutboxEntity.create()
			.withEventType("UPDATE")
			.withEventSubType("ERRAND")
			.withStartAllowed(false);

		final var event = ProcessEventMapper.toErrandEvent(row);

		assertThat(event.getEventType()).isEqualTo(ErrandEvent.EventTypeEnum.UPDATE);
		assertThat(event.getEventSubType()).isEqualTo("ERRAND");
		assertThat(event.getDecision()).isNull();
		assertThat(event.getStartVariables()).isNull();
	}

	@Test
	void toErrandEventForDeletion() {
		final var row = ProcessEventOutboxEntity.create()
			.withEventType("DELETE")
			.withEventSubType("ERRAND")
			.withStartAllowed(false);

		final var event = ProcessEventMapper.toErrandEvent(row);

		assertThat(event.getEventType()).isEqualTo(ErrandEvent.EventTypeEnum.DELETE);
		assertThat(event.getEventSubType()).isEqualTo("ERRAND");
	}
}
