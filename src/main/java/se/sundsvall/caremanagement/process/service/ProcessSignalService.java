package se.sundsvall.caremanagement.process.service;

import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.core.spi.ErrandQueryService;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessActivityRepository;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessRepository;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessSignalRepository;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessActivityEntity;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.support.Identifier;

import static java.time.temporal.ChronoUnit.MICROS;
import static java.util.Optional.ofNullable;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.caremanagement.process.integration.db.model.ActivitySeverity.INFO;
import static se.sundsvall.dept44.support.Identifier.Type.AD_ACCOUNT;

/** Steps a process past the gate it waits at, by sending pw-drakel one of the signals the process waits for. */
@Service
public class ProcessSignalService {

	static final String SIGNAL_ACTIVITY_TYPE = "SIGNAL";

	private static final String NOT_AN_AD_ACCOUNT = "A signal steps a process on behalf of a person, and has to be sent by an ad account";
	private static final String ERRAND_NOT_FOUND = "An errand with id '%s' could not be found in namespace '%s' for municipality with id '%s'";
	private static final String NO_SUCH_INSTANCE = "The errand '%s' has no process instance '%s'";
	private static final String PROCESS_ENDED = "The process instance '%s' has completed and waits for no signal";
	private static final String SIGNAL_NOT_AWAITED = "The process instance '%s' does not wait for the signal '%s'. Read the processes again to see what it waits for now";
	private static final String SIGNAL_SENT = "signal '%s' sent by %s";

	private final ErrandProcessRepository processRepository;
	private final ErrandProcessActivityRepository activityRepository;
	private final ErrandProcessSignalRepository signalRepository;
	private final ErrandQueryService errandQueryService;
	private final ProcessEventPublisher processEventPublisher;
	private final Clock clock;

	ProcessSignalService(final ErrandProcessRepository processRepository, final ErrandProcessActivityRepository activityRepository,
		final ErrandProcessSignalRepository signalRepository, final ErrandQueryService errandQueryService, final ProcessEventPublisher processEventPublisher,
		final Clock clock) {
		this.processRepository = processRepository;
		this.activityRepository = activityRepository;
		this.signalRepository = signalRepository;
		this.errandQueryService = errandQueryService;
		this.processEventPublisher = processEventPublisher;
		this.clock = clock;
	}

	/**
	 * Takes only a signal the instance waits for right now, matched exactly, and none for a completed instance. Consumes
	 * nothing: until the process reports again, the same signal is taken again.
	 */
	@Transactional
	public void signalProcess(final String municipalityId, final String namespace, final String errandId, final String processInstanceId, final String signal) {
		final var sender = ofNullable(Identifier.get())
			.filter(identifier -> identifier.getType() == AD_ACCOUNT)
			.map(Identifier::getValue)
			.orElseThrow(() -> Problem.valueOf(FORBIDDEN, NOT_AN_AD_ACCOUNT));

		if (!errandQueryService.existsWithLock(municipalityId, namespace, errandId)) {
			throw Problem.valueOf(NOT_FOUND, ERRAND_NOT_FOUND.formatted(errandId, namespace, municipalityId));
		}

		final var process = processRepository.findByProcessInstanceIdAndErrandId(processInstanceId, errandId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, NO_SUCH_INSTANCE.formatted(errandId, processInstanceId)));

		if (!process.getProcessStatus().isTakingSignals()) {
			throw Problem.valueOf(CONFLICT, PROCESS_ENDED.formatted(processInstanceId));
		}

		final var awaited = signalRepository.findByErrandProcessIdOrderBySortOrderAsc(process.getId()).stream()
			.filter(candidate -> candidate.getName().equals(signal))
			.findFirst()
			.orElseThrow(() -> Problem.valueOf(CONFLICT, SIGNAL_NOT_AWAITED.formatted(processInstanceId, signal)));

		activityRepository.save(ErrandProcessActivityEntity.create()
			.withErrandProcessId(process.getId())
			.withErrandId(errandId)
			.withActivityType(SIGNAL_ACTIVITY_TYPE)
			.withActivityId(awaited.getName())
			.withActivityName(awaited.getLabel())
			.withSeverity(INFO)
			.withMessage(SIGNAL_SENT.formatted(awaited.getName(), sender))
			.withOccurredAt(OffsetDateTime.now(clock).truncatedTo(MICROS)));

		processEventPublisher.publishSignal(municipalityId, namespace, errandId, awaited.getName());
	}
}
