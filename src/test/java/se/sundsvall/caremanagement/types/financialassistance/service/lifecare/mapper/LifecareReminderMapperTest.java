package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper;

import generated.se.sundsvall.lifecareintegrator.Reminder;
import generated.se.sundsvall.lifecareintegrator.ReminderChoice;
import generated.se.sundsvall.lifecareintegrator.ReminderOptions;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareReminder;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareReminderChoice;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareReminderOptions;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareReminderRequest;
import se.sundsvall.dept44.problem.Problem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareReminderMapper.toChangeRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareReminderMapper.toCreateRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareReminderMapper.toReminderOptions;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareReminderMapper.toReminders;

class LifecareReminderMapperTest {

	private static final LifecareReminderRequest REQUEST = LifecareReminderRequest.create().withReminderDate("2026-09-30").withText("Kontrollera hyran").withPriority(2).withStatus(3);

	@Test
	void toRemindersMapsEveryFieldAndSkipsNulls() {
		final var reminder = new Reminder().id(40).date(LocalDate.of(2026, 9, 23)).status("Ej påbörjad").statusCode(3).priority("Normal").priorityCode(2)
			.type("Manuell bevakning insats").objectType("IFO.Insats").text("Hej").caseworker("Test Handläggare").caseworkerId("TEST");

		assertThat(toReminders(Arrays.asList(reminder, null, new Reminder().id(41)))).containsExactly(
			LifecareReminder.create().withId(40).withDate("2026-09-23").withStatus("Ej påbörjad").withStatusCode(3).withPriority("Normal").withPriorityCode(2)
				.withType("Manuell bevakning insats").withObjectType("IFO.Insats").withText("Hej").withCaseworker("Test Handläggare").withCaseworkerId("TEST"),
			LifecareReminder.create().withId(41));
	}

	@Test
	void toReminderOptionsMapsTheChoicesAndDefaults() {
		final var options = new ReminderOptions().priorities(Arrays.asList(new ReminderChoice().code(2).text("Normal"), null))
			.statuses(List.of(new ReminderChoice().code(3).text("Ej påbörjad"))).defaultPriority(2).defaultStatus(3);

		assertThat(toReminderOptions(options)).isEqualTo(LifecareReminderOptions.create()
			.withPriorities(List.of(LifecareReminderChoice.create().withCode(2).withText("Normal")))
			.withStatuses(List.of(LifecareReminderChoice.create().withCode(3).withText("Ej påbörjad")))
			.withDefaultPriority(2)
			.withDefaultStatus(3));
	}

	@Test
	void toCreateRequestCarriesThePartyAndTheForm() {
		final var request = toCreateRequest("party-1", REQUEST);

		assertThat(request.getPartyId()).isEqualTo("party-1");
		assertThat(request.getReminderDate()).isEqualTo(LocalDate.of(2026, 9, 30));
		assertThat(request.getText()).isEqualTo("Kontrollera hyran");
		assertThat(request.getPriority()).isEqualTo(2);
		assertThat(request.getStatus()).isEqualTo(3);
	}

	@Test
	void toChangeRequestCarriesTheForm() {
		final var request = toChangeRequest(REQUEST);

		assertThat(request.getReminderDate()).isEqualTo(LocalDate.of(2026, 9, 30));
		assertThat(request.getText()).isEqualTo("Kontrollera hyran");
		assertThat(request.getPriority()).isEqualTo(2);
		assertThat(request.getStatus()).isEqualTo(3);
	}

	@Test
	void anImpossibleDateIsRefused() {
		assertThatThrownBy(() -> toChangeRequest(LifecareReminderRequest.create().withReminderDate("2026-02-30")))
			.isInstanceOf(Problem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasFieldOrPropertyWithValue("detail", "Not a date: 2026-02-30");
	}
}
