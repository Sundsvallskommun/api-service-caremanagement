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

/**
 * Asks pw-drakel to start a financial assistance process on an errand, through the process event outbox. The errand's
 * type slug picks the process: a renewal starts the full decision-support process
 * ({@code rakel-ekonomiskt-bistand-ateransokan}),
 * a supplementary application {@code rakel-ekonomiskt-bistand-tillaggsansokan} and a new application
 * {@code rakel-ekonomiskt-bistand-nyansokan}.
 *
 * <p>
 * Every caller — the intake ({@link FinancialAssistanceErrandCreatedListener}), the manual-review release
 * ({@link FinancialAssistanceReleaseListener}) and the start retry — goes through {@link #startFor}, so a frozen errand
 * resumes in the flow of the type the citizen actually applied for.
 *
 * <p>
 * The start carries the applicant and optional co-applicant partyIds, the application month and the SSBTEK fetch window
 * (fromDate/toDate) derived from it. The household's personnummer are deliberately <strong>not</strong> sent, though
 * the SSBTEK lookup keys on them: the engine keeps every process variable in its history for the model's TTL, where no
 * gallring reaches it. The beredning step resolves them per run from {@code /household-identifiers} instead, which puts
 * every disclosure in the errand's event log.
 */
@Component
class FinancialAssistanceProcessStarter {

	static final String PROCESS_KEY_RENEWAL = "rakel-ekonomiskt-bistand-ateransokan";
	static final String PROCESS_KEY_SUPPLEMENTARY = "rakel-ekonomiskt-bistand-tillaggsansokan";
	static final String PROCESS_KEY_NEW = "rakel-ekonomiskt-bistand-nyansokan";

	/** The process each financial assistance type starts — the single place the intake and the release agree on. */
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

	/**
	 * Ask for the process belonging to {@code typeSlug} on {@code errandId}, unless a start was written for it before. A
	 * slug outside the three financial assistance types has no process. Runs in the caller's transaction; a start that
	 * cannot be written fails it.
	 */
	void startFor(final String typeSlug, final String municipalityId, final String namespace, final String errandId, final FinancialAssistanceEntity entity) {
		processKey(typeSlug)
			.filter(_ -> !processEventPublisher.hasStartEvent(errandId))
			.ifPresent(processKey -> processEventPublisher.publishStart(municipalityId, namespace, errandId, processKey, toStartVariables(entity, LocalDate.now(clock))));
	}

	/** The process a financial assistance type starts, when the slug is one of the three financial assistance types. */
	static Optional<String> processKey(final String typeSlug) {
		return Optional.ofNullable(typeSlug).map(PROCESS_KEY_BY_SLUG::get);
	}

	private static ProcessStartVariables toStartVariables(final FinancialAssistanceEntity entity, final LocalDate today) {
		final var applicationMonth = applicationMonth(entity);
		// Fetch comparison- (M-2) through the application period (M): SSBTEK payouts attributed to the control period
		// (M-1) are often paid the following month, so the window reaches into M; the rules DMN then selects the periods.
		// SSBTEK has no future payments and financial-aid refuses an end after today, so the window ends today at the latest.
		final var fromDate = applicationMonth.map(month -> month.minusMonths(2).atDay(1).toString()).orElse(null);
		final var toDate = applicationMonth.map(month -> earliest(month.atEndOfMonth(), today).toString()).orElse(null);
		return new ProcessStartVariables(
			partyId(entity, ROLE_APPLICANT).orElse(null),
			partyId(entity, ROLE_CO_APPLICANT).orElse(null),
			applicationMonth.map(YearMonth::toString).orElse(null),
			fromDate,
			toDate);
	}

	/** The partyId of the first person holding {@code role} on the application, when one carries a partyId. */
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

	/** The application month from the period, present only when both year and month are set. */
	private static Optional<YearMonth> applicationMonth(final FinancialAssistanceEntity entity) {
		return Optional.ofNullable(entity.getPeriodYear())
			.flatMap(year -> Optional.ofNullable(entity.getPeriodMonth()).map(month -> YearMonth.of(year, month)));
	}
}
