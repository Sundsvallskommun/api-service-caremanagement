package se.sundsvall.caremanagement.types.financialassistance.service.event;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.process.service.ProcessEventPublisher;
import se.sundsvall.caremanagement.process.service.ProcessStartVariables;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaPerson;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;

import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.ROLE_APPLICANT;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.ROLE_CO_APPLICANT;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUG_NEW;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUG_RENEWAL;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUG_SUPPLEMENTARY;

@Component
class FinancialAssistanceProcessStarter {

	static final String PROCESS_KEY_RENEWAL = "rakel-ekonomiskt-bistand-ateransokan";
	static final String PROCESS_KEY_SUPPLEMENTARY = "rakel-ekonomiskt-bistand-tillaggsansokan";
	static final String PROCESS_KEY_NEW = "rakel-ekonomiskt-bistand-nyansokan";

	private static final Map<String, String> PROCESS_KEY_BY_SLUG = Map.of(
		SLUG_RENEWAL, PROCESS_KEY_RENEWAL,
		SLUG_SUPPLEMENTARY, PROCESS_KEY_SUPPLEMENTARY,
		SLUG_NEW, PROCESS_KEY_NEW);

	private final ProcessEventPublisher processEventPublisher;
	private final Clock clock;

	FinancialAssistanceProcessStarter(final ProcessEventPublisher processEventPublisher, final Clock clock) {
		this.processEventPublisher = processEventPublisher;
		this.clock = clock;
	}

	void startFor(final String typeSlug, final String municipalityId, final String namespace, final String errandId, final FinancialAssistanceEntity entity) {
		processKey(typeSlug)
			.filter(_ -> !processEventPublisher.hasStartEvent(errandId))
			.ifPresent(processKey -> processEventPublisher.publishStart(municipalityId, namespace, errandId, processKey, toStartVariables(entity, LocalDate.now(clock))));
	}

	static Optional<String> processKey(final String typeSlug) {
		return Optional.ofNullable(typeSlug).map(PROCESS_KEY_BY_SLUG::get);
	}

	// No personal numbers, though SSBTEK keys on them: the engine keeps every variable in its history. The preparation
	// step reads them per run from /household-identifiers instead.
	private static ProcessStartVariables toStartVariables(final FinancialAssistanceEntity entity, final LocalDate today) {
		final var applicationMonth = applicationMonth(entity);
		// M−2 through M: payments for the control month are often paid the month after. Ends today at the latest, since
		// financial-aid refuses a later end.
		final var fromDate = applicationMonth.map(month -> month.minusMonths(2).atDay(1).toString()).orElse(null);
		final var toDate = applicationMonth.map(month -> earliest(month.atEndOfMonth(), today).toString()).orElse(null);
		return new ProcessStartVariables(
			partyId(entity, ROLE_APPLICANT).orElse(null),
			partyId(entity, ROLE_CO_APPLICANT).orElse(null),
			applicationMonth.map(YearMonth::toString).orElse(null),
			fromDate,
			toDate);
	}

	private static Optional<String> partyId(final FinancialAssistanceEntity entity, final String role) {
		return Optional.ofNullable(entity.getPersons()).orElseGet(List::of).stream()
			.filter(person -> role.equals(person.getRole()))
			.map(FaPerson::getPartyId)
			.filter(StringUtils::hasText)
			.findFirst();
	}

	private static LocalDate earliest(final LocalDate first, final LocalDate second) {
		if (first.isAfter(second)) {
			return second;
		}
		return first;
	}

	private static Optional<YearMonth> applicationMonth(final FinancialAssistanceEntity entity) {
		return Optional.ofNullable(entity.getPeriodYear())
			.flatMap(year -> Optional.ofNullable(entity.getPeriodMonth()).map(month -> YearMonth.of(year, month)));
	}
}
