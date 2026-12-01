package se.sundsvall.caremanagement.types.financialassistance.service.event;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.core.api.model.Errand;
import se.sundsvall.caremanagement.core.service.event.ErrandCreated;
import se.sundsvall.caremanagement.core.spi.ErrandQueryService;
import se.sundsvall.caremanagement.process.service.ProcessEventPublisher;

import static java.util.Optional.ofNullable;
import static org.springframework.util.StringUtils.hasText;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUGS;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_RECEIVED;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

/**
 * Asks again for the process of a financial assistance errand whose start at creation was never written. The intake
 * ({@link FinancialAssistanceErrandCreatedListener}) runs after the errand's commit; if it fails before it writes the
 * start to the process event outbox, nothing else would ever start the errand's process, and it would stay
 * {@code RECEIVED} for good.
 *
 * <p>
 * An errand is a candidate when it is a financial assistance errand in status exactly {@code RECEIVED}, has no process
 * instance reported, and was created between {@code maxAge} and {@code minAge} ago. The lower bound keeps the job clear
 * of the start that follows the creation; the upper one makes the retrying finite. An errand frozen as
 * {@code NEEDS_MANUAL_REVIEW} is never selected; a caseworker releases it ({@link FinancialAssistanceReleaseListener}).
 *
 * <p>
 * For each candidate:
 * <ol>
 * <li>Skip it when a start was already written to the outbox: the outbox delivers it, and pw-drakel reports the
 * instance once it runs.</li>
 * <li>Run the classification the creation runs ({@link FinancialAssistanceErrandCreatedProcessor#assignAndClassify}) —
 * default caseworker, protected identity, recently closed. The protected-identity check is the hard stop before
 * automatic preparation reads SSBTEK and writes to Lifecare: a retry must not be a way around it.</li>
 * <li>Ask for the process through {@link FinancialAssistanceErrandCreatedProcessor#startProcess}, the same path as the
 * normal start.</li>
 * </ol>
 *
 * <p>
 * Every errand is handled on its own: a failure is logged as a warning (errand id only) and the rest of the batch still
 * runs. An errand still unstarted when it passes {@code maxAge} is logged once, as an error, and left alone. "Once"
 * holds for as long as this node runs; the report only looks {@value #AGED_OUT_REPORT_WINDOW_HOURS} hours past
 * {@code maxAge}.
 */
@Component
@EnableConfigurationProperties(FinancialAssistanceProcessStartRetryProperties.class)
class FinancialAssistanceProcessStartRetryWorker {

	/** How far past {@code maxAge} an unstarted errand is still reported as aged out. */
	static final long AGED_OUT_REPORT_WINDOW_HOURS = 24;

	private static final Logger LOG = LoggerFactory.getLogger(FinancialAssistanceProcessStartRetryWorker.class);

	/**
	 * What a run found and did.
	 *
	 * @param candidates       errands still received without a process and young enough to retry
	 * @param started          of those, the ones whose start is now written
	 * @param alreadyRequested of those, the ones whose start was already written — left as they are
	 * @param held             of those, the ones a guard froze for manual review instead of starting
	 * @param failed           of those, the ones whose start could not be written
	 * @param agedOut          errands unstarted for longer than {@code maxAge}, reported and not retried
	 */
	record Result(int candidates, int started, int alreadyRequested, int held, int failed, int agedOut) {}

	private enum Attempt {
		STARTED, ALREADY_REQUESTED, HELD, FAILED, SKIPPED
	}

	private final ErrandQueryService errandQueryService;
	private final ProcessEventPublisher processEventPublisher;
	private final FinancialAssistanceErrandCreatedProcessor processor;
	private final FinancialAssistanceProcessStartRetryProperties properties;

	/** Errands already reported as aged out by this node, so each is reported once per run of the node. */
	private final Set<String> reportedAgedOut = ConcurrentHashMap.newKeySet();

	FinancialAssistanceProcessStartRetryWorker(final ErrandQueryService errandQueryService, final ProcessEventPublisher processEventPublisher,
		final FinancialAssistanceErrandCreatedProcessor processor, final FinancialAssistanceProcessStartRetryProperties properties) {
		this.errandQueryService = errandQueryService;
		this.processEventPublisher = processEventPublisher;
		this.processor = processor;
		this.properties = properties;
	}

	Result retryUnstarted() {
		if (!properties.enabled()) {
			return new Result(0, 0, 0, 0, 0, 0);
		}

		final var now = OffsetDateTime.now(ZoneId.systemDefault());
		final var retryFrom = now.minus(properties.maxAge());
		final var unstarted = errandQueryService.findWithoutProcessInstance(properties.municipalityId(), properties.namespace(), SLUGS,
			STATUS_RECEIVED, retryFrom.minusHours(AGED_OUT_REPORT_WINDOW_HOURS), now.minus(properties.minAge()));

		final var agedOut = unstarted.stream().filter(errand -> isCreatedBefore(errand, retryFrom)).toList();
		final var retryable = unstarted.stream()
			.filter(errand -> !isCreatedBefore(errand, retryFrom))
			.filter(errand -> FinancialAssistanceProcessStarter.processKey(errand.getTypeSlug()).isPresent())
			.toList();

		reportAgedOut(agedOut);

		final var tally = new EnumMap<Attempt, Integer>(Attempt.class);
		retryable.forEach(errand -> tally.merge(retryOne(errand), 1, Integer::sum));

		return new Result(retryable.size(), count(tally, Attempt.STARTED), count(tally, Attempt.ALREADY_REQUESTED), count(tally, Attempt.HELD),
			count(tally, Attempt.FAILED), agedOut.size());
	}

	/** One errand, its failures kept to it so the rest of the batch still runs. */
	private Attempt retryOne(final Errand errand) {
		final var errandId = errand.getId();
		try {
			if (processEventPublisher.hasStartEvent(errandId)) {
				return Attempt.ALREADY_REQUESTED;
			}
			// The batch was read some time ago; a caseworker or the process itself may have moved the errand on since.
			if (current(errand).filter(this::isUnstarted).isEmpty()) {
				return Attempt.SKIPPED;
			}
			final var event = new ErrandCreated(errandId, errand.getTypeSlug(), errand.getMunicipalityId(), errand.getNamespace(),
				errand.getReporterUserId(), errand.getAssignedUserId(), errand.getCreated());
			return switch (processor.assignAndClassify(event)) {
				case NOT_FINANCIAL_ASSISTANCE -> {
					LOG.info("Errand {} carries no financial assistance data; nothing to start", sanitizeForLogging(errandId));
					yield Attempt.SKIPPED;
				}
				case FROZEN -> {
					LOG.info("Errand {} held for manual review instead of a process start", sanitizeForLogging(errandId));
					yield Attempt.HELD;
				}
				case PROCEED -> start(event);
			};
		} catch (final RuntimeException e) {
			// The exception type only: what a lookup echoes back may concern the applicant.
			LOG.warn("Retrying the process start for errand {} failed ({}); the next run tries again until the errand is {} old",
				sanitizeForLogging(errandId), e.getClass().getSimpleName(), properties.maxAge());
			return Attempt.FAILED;
		}
	}

	private Attempt start(final ErrandCreated event) {
		processor.startProcess(event);
		if (processEventPublisher.hasStartEvent(event.errandId())) {
			LOG.info("Asked for the process of errand {} on retry", sanitizeForLogging(event.errandId()));
			return Attempt.STARTED;
		}
		LOG.warn("The retried process start for errand {} was not written; the next run tries again until the errand is {} old",
			sanitizeForLogging(event.errandId()), properties.maxAge());
		return Attempt.FAILED;
	}

	/** One error per errand that has run out of retries — it is what tells someone the errand needs a hand. */
	private void reportAgedOut(final List<Errand> agedOut) {
		// Only ever remember what is still in the window, so the memory follows the window instead of growing.
		reportedAgedOut.retainAll(agedOut.stream().map(Errand::getId).collect(Collectors.toSet()));
		agedOut.stream()
			.filter(errand -> reportedAgedOut.add(errand.getId()))
			.forEach(errand -> LOG.error("Errand {} is still received without a process more than {} after it was created; it is no longer retried and needs its process started by hand",
				sanitizeForLogging(errand.getId()), properties.maxAge()));
	}

	private Optional<Errand> current(final Errand errand) {
		return errandQueryService.findErrand(errand.getMunicipalityId(), errand.getNamespace(), errand.getId());
	}

	private boolean isUnstarted(final Errand errand) {
		return STATUS_RECEIVED.equals(errand.getStatus()) && !hasText(errand.getProcessInstanceId());
	}

	private static boolean isCreatedBefore(final Errand errand, final OffsetDateTime cutoff) {
		return ofNullable(errand.getCreated()).map(created -> created.isBefore(cutoff)).orElse(false);
	}

	private static int count(final Map<Attempt, Integer> tally, final Attempt attempt) {
		return tally.getOrDefault(attempt, 0);
	}
}
