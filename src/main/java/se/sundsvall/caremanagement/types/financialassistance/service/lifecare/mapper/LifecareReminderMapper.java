package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper;

import generated.se.sundsvall.lifecareintegrator.ChangeReminderRequest;
import generated.se.sundsvall.lifecareintegrator.CreateReminderRequest;
import generated.se.sundsvall.lifecareintegrator.Reminder;
import generated.se.sundsvall.lifecareintegrator.ReminderChoice;
import generated.se.sundsvall.lifecareintegrator.ReminderOptions;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareReminder;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareReminderChoice;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareReminderOptions;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareReminderRequest;
import se.sundsvall.dept44.problem.Problem;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

/**
 * Maps lifecare-integrator's bevakningar and their options onto careM's API models, and careM's bevakning onto the
 * integrator's create and change requests.
 */
public final class LifecareReminderMapper {

	private LifecareReminderMapper() {}

	public static List<LifecareReminder> toReminders(final List<Reminder> reminders) {
		return reminders.stream()
			.filter(Objects::nonNull)
			.map(LifecareReminderMapper::toReminder)
			.toList();
	}

	public static LifecareReminderOptions toReminderOptions(final ReminderOptions options) {
		return LifecareReminderOptions.create()
			.withPriorities(toChoices(options.getPriorities()))
			.withStatuses(toChoices(options.getStatuses()))
			.withDefaultPriority(options.getDefaultPriority())
			.withDefaultStatus(options.getDefaultStatus());
	}

	public static CreateReminderRequest toCreateRequest(final String partyId, final LifecareReminderRequest request) {
		return new CreateReminderRequest()
			.partyId(partyId)
			.reminderDate(toDate(request.getReminderDate()))
			.text(request.getText())
			.priority(request.getPriority())
			.status(request.getStatus());
	}

	public static ChangeReminderRequest toChangeRequest(final LifecareReminderRequest request) {
		return new ChangeReminderRequest()
			.reminderDate(toDate(request.getReminderDate()))
			.text(request.getText())
			.priority(request.getPriority())
			.status(request.getStatus());
	}

	private static LifecareReminder toReminder(final Reminder reminder) {
		return LifecareReminder.create()
			.withId(reminder.getId())
			.withDate(Optional.ofNullable(reminder.getDate()).map(LocalDate::toString).orElse(null))
			.withStatus(reminder.getStatus())
			.withStatusCode(reminder.getStatusCode())
			.withPriority(reminder.getPriority())
			.withPriorityCode(reminder.getPriorityCode())
			.withType(reminder.getType())
			.withObjectType(reminder.getObjectType())
			.withText(reminder.getText())
			.withCaseworker(reminder.getCaseworker())
			.withCaseworkerId(reminder.getCaseworkerId());
	}

	private static List<LifecareReminderChoice> toChoices(final List<ReminderChoice> choices) {
		return choices.stream()
			.filter(Objects::nonNull)
			.map(choice -> LifecareReminderChoice.create().withCode(choice.getCode()).withText(choice.getText()))
			.toList();
	}

	private static LocalDate toDate(final String date) {
		try {
			return LocalDate.parse(date);
		} catch (final DateTimeParseException _) {
			throw Problem.valueOf(BAD_REQUEST, "Not a date: " + date);
		}
	}
}
