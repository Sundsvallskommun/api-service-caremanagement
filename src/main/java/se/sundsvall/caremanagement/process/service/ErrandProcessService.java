package se.sundsvall.caremanagement.process.service;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.core.spi.ErrandQueryService;
import se.sundsvall.caremanagement.process.api.model.ErrandProcess;
import se.sundsvall.caremanagement.process.api.model.ErrandProcessReport;
import se.sundsvall.caremanagement.process.api.model.ProcessActivity;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessActivityRepository;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessRepository;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessSignalRepository;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessActivityEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessSignalEntity;
import se.sundsvall.caremanagement.shared.ErrandAccessGuard;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.support.Identifier;

import static java.time.temporal.ChronoUnit.MICROS;
import static java.util.Collections.emptyList;
import static java.util.Collections.emptyMap;
import static java.util.Objects.isNull;
import static java.util.Objects.nonNull;
import static java.util.Optional.ofNullable;
import static java.util.function.Function.identity;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.caremanagement.process.integration.db.model.ActivitySeverity.WARN;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.COMPLETED;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.FAILED;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.RUNNING;
import static se.sundsvall.caremanagement.process.integration.pwdrakel.configuration.PwDrakelConfiguration.CLIENT_ID;
import static se.sundsvall.caremanagement.process.service.mapper.ErrandProcessMapper.toErrandProcess;
import static se.sundsvall.caremanagement.process.service.mapper.ErrandProcessMapper.toErrandProcessActivityEntity;
import static se.sundsvall.caremanagement.process.service.mapper.ErrandProcessMapper.toErrandProcessEntity;
import static se.sundsvall.caremanagement.process.service.mapper.ErrandProcessMapper.toErrandProcesses;
import static se.sundsvall.caremanagement.process.service.mapper.ErrandProcessMapper.toProcessActivity;
import static se.sundsvall.caremanagement.process.service.mapper.ErrandProcessMapper.toProcessStatus;
import static se.sundsvall.caremanagement.process.service.mapper.ErrandProcessMapper.updateErrandProcessEntity;
import static se.sundsvall.dept44.support.Identifier.Type.AD_ACCOUNT;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

/** The state pw-drakel reports about the process of an errand, and the reading of it. */
@Service
public class ErrandProcessService {

	static final String CONCURRENCY_ACTIVITY_TYPE = "CONCURRENCY";

	private static final String INSTANCE_ID_MISMATCH = "The process instance id '%s' in the body differs from '%s' in the path";
	private static final String MISSING_IDENTIFIER = "A report must name its sender in the '%s' header";
	private static final String SENDER_IS_A_PERSON = "A report is taken only from a process service, not from an ad account";
	private static final String WRONG_SENDER = "A report is taken only from '%s', not from '%s'";
	private static final String WRONG_PROCESS_SERVICE = "The process service '%s' is not '%s', the only one reporting to this service";
	private static final String ERRAND_NOT_FOUND = "An errand with id '%s' could not be found in namespace '%s' for municipality with id '%s'";
	private static final String INSTANCE_ON_OTHER_ERRAND = "The process instance '%s' belongs to another errand and cannot be reported on errand '%s'";
	private static final String OTHER_LIVE_INSTANCE = "The errand '%s' already has a live process instance '%s' and cannot be given another one";
	private static final String OTHER_PROCESS_KEY = "The errand '%s' already runs a process other than '%s', and every instance of an errand runs the same process";
	private static final String PROCESS_LIFE_OVER = "The errand '%s' has a process that ran to its end, and a completed process is never started again";
	private static final String UNSORTABLE_ACTIVITY_PROPERTY = "The activity log cannot be sorted by '%s'. It can be sorted by: %s";
	private static final String CONCURRENT_TASKS_DETECTED = """
		concurrent external tasks detected: task '%s' reported RUNNING while task '%s' was still working. Two branches of \
		the process instance are changing the errand at once - take the parallel gateway out of the model, or leave the \
		errand writes to one branch alone""";
	private static final String CONCURRENT_TASKS_ERROR_CODE = "CONCURRENT_EXTERNAL_TASKS";

	private static final List<String> SORTABLE_ACTIVITY_PROPERTIES = List.of("id", "activityType", "activityId", "activityName", "severity", "message", "errorCode", "occurredAt",
		"created");

	private static final Logger LOG = LoggerFactory.getLogger(ErrandProcessService.class);

	private final ErrandProcessRepository processRepository;
	private final ErrandProcessActivityRepository activityRepository;
	private final ErrandProcessSignalRepository signalRepository;
	private final ErrandQueryService errandQueryService;
	private final ErrandService errandService;
	private final ErrandAccessGuard errandAccessGuard;
	private final TransactionTemplate transactionTemplate;
	private final Clock clock;

	ErrandProcessService(final ErrandProcessRepository processRepository, final ErrandProcessActivityRepository activityRepository,
		final ErrandProcessSignalRepository signalRepository, final ErrandQueryService errandQueryService, final ErrandService errandService,
		final ErrandAccessGuard errandAccessGuard, final PlatformTransactionManager transactionManager, final Clock clock) {
		this.processRepository = processRepository;
		this.activityRepository = activityRepository;
		this.signalRepository = signalRepository;
		this.errandQueryService = errandQueryService;
		this.errandService = errandService;
		this.errandAccessGuard = errandAccessGuard;
		this.transactionTemplate = new TransactionTemplate(transactionManager);
		this.clock = clock;
	}

	/**
	 * Takes the report of a work step, creating the row for the instance on the first report about it. A completed
	 * instance, and a failed one once another instance of the errand has completed, stays as it is whatever is reported.
	 * The errand's process instance is set from the first report on an errand that has none.
	 */
	public ErrandProcessResult reportProcess(final String municipalityId, final String namespace, final String errandId, final String processInstanceId,
		final ErrandProcessReport report) {
		if (nonNull(report.getProcessInstanceId()) && !processInstanceId.equals(report.getProcessInstanceId())) {
			throw Problem.valueOf(BAD_REQUEST, INSTANCE_ID_MISMATCH.formatted(report.getProcessInstanceId(), processInstanceId));
		}
		verifySenderOfReport(report);

		return writeWithCollisionRecovery(errandId, processInstanceId, () -> {
			final var result = reportInTransaction(municipalityId, namespace, errandId, processInstanceId, report);
			errandService.linkProcessInstanceIfUnlinked(municipalityId, namespace, errandId, processInstanceId);
			return result;
		});
	}

	@Transactional(readOnly = true)
	public List<ErrandProcess> readProcesses(final String municipalityId, final String namespace, final String errandId) {
		errandAccessGuard.verifyExistingErrand(municipalityId, namespace, errandId);
		final var instances = processRepository.findByErrandIdOrderByCreatedDesc(errandId);
		return toErrandProcesses(instances, findSignals(instances));
	}

	/** Narrowing to an instance the errand never had answers an empty page. */
	@Transactional(readOnly = true)
	public Page<ProcessActivity> readProcessActivities(final String municipalityId, final String namespace, final String errandId, final String processInstanceId,
		final Pageable pageable) {
		verifySortableActivityProperties(pageable);
		errandAccessGuard.verifyExistingErrand(municipalityId, namespace, errandId);

		if (isNull(processInstanceId)) {
			final var page = activityRepository.findByErrandId(errandId, pageable);
			final var processInstanceIds = findProcessInstanceIds(page.getContent());
			return page.map(entity -> toProcessActivity(entity, processInstanceIds));
		}

		return processRepository.findByProcessInstanceIdAndErrandId(processInstanceId, errandId)
			.map(instance -> activityRepository.findByErrandIdAndErrandProcessId(errandId, instance.getId(), pageable)
				.map(entity -> toProcessActivity(entity, Map.of(instance.getId(), processInstanceId))))
			.orElseGet(() -> Page.empty(pageable));
	}

	private ErrandProcessResult reportInTransaction(final String municipalityId, final String namespace, final String errandId, final String processInstanceId,
		final ErrandProcessReport report) {
		lockErrand(municipalityId, namespace, errandId);
		final var existing = processRepository.findByProcessInstanceId(processInstanceId).orElse(null);

		if (isNull(existing)) {
			return createProcess(municipalityId, namespace, errandId, processInstanceId, report);
		}

		verifyBelongsToErrand(existing, errandId);
		verifySameProcessKey(existing, report);

		if (isSettled(existing, report)) {
			LOG.info("Report of {} on the {} process instance '{}' of errand '{}' leaves the instance as it is", sanitizeForLogging(report.getProcessStatus()),
				existing.getProcessStatus(), sanitizeForLogging(processInstanceId), sanitizeForLogging(errandId));
			storeActivities(existing, errandId, report);
			return new ErrandProcessResult(toErrandProcess(existing, emptyList()), false);
		}

		verifyNoOtherLiveInstance(processRepository.findByErrandIdOrderByCreatedDesc(errandId), errandId, processInstanceId, report);

		final var displaced = trackOutstandingTask(existing, report);
		updateErrandProcessEntity(existing, report, clock);
		final var saved = processRepository.saveAndFlush(existing);

		if (nonNull(displaced)) {
			logConcurrentTasks(saved, errandId, report.getExternalTaskId(), displaced);
		}
		storeActivities(saved, errandId, report);

		final var signals = replaceAwaitingSignals(saved, signalRepository.findByErrandProcessIdOrderBySortOrderAsc(saved.getId()), report);
		return new ErrandProcessResult(toErrandProcess(saved, signals), false);
	}

	private ErrandProcessResult createProcess(final String municipalityId, final String namespace, final String errandId, final String processInstanceId,
		final ErrandProcessReport report) {
		final var instances = processRepository.findByErrandIdOrderByCreatedDesc(errandId);

		verifyProcessLifeNotOver(instances, errandId);
		verifySameProcessKeyAsErrand(instances, errandId, report.getProcessKey());
		verifyNoOtherLiveInstance(instances, errandId, processInstanceId, report);

		final var entity = toErrandProcessEntity(municipalityId, namespace, errandId, processInstanceId, report);
		entity.applyStatus(toProcessStatus(report), clock);
		trackOutstandingTask(entity, report);

		final var saved = processRepository.saveAndFlush(entity);
		storeActivities(saved, errandId, report);

		return new ErrandProcessResult(toErrandProcess(saved, replaceAwaitingSignals(saved, emptyList(), report)), true);
	}

	/**
	 * Runs the write in a transaction of its own, and once more after losing a race for a unique key to a write on another
	 * errand. Writes on the same errand are serialised by the errand lock, so the second attempt reads what won the race.
	 */
	private ErrandProcessResult writeWithCollisionRecovery(final String errandId, final String processInstanceId, final Supplier<ErrandProcessResult> attempt) {
		try {
			return transactionTemplate.execute(_ -> attempt.get());
		} catch (final DataIntegrityViolationException lostTheRace) {
			LOG.warn("Retrying the report on process instance '{}' of errand '{}' after an integrity violation", sanitizeForLogging(processInstanceId),
				sanitizeForLogging(errandId), lostTheRace);
			return transactionTemplate.execute(_ -> attempt.get());
		}
	}

	private void lockErrand(final String municipalityId, final String namespace, final String errandId) {
		if (!errandQueryService.existsWithLock(municipalityId, namespace, errandId)) {
			throw Problem.valueOf(NOT_FOUND, ERRAND_NOT_FOUND.formatted(errandId, namespace, municipalityId));
		}
	}

	private static void verifySenderOfReport(final ErrandProcessReport report) {
		final var sender = Identifier.get();
		if (isNull(sender)) {
			throw Problem.valueOf(BAD_REQUEST, MISSING_IDENTIFIER.formatted(Identifier.HEADER_NAME));
		}
		if (sender.getType() == AD_ACCOUNT) {
			throw Problem.valueOf(BAD_REQUEST, SENDER_IS_A_PERSON);
		}
		if (!CLIENT_ID.equals(sender.getValue())) {
			throw Problem.valueOf(BAD_REQUEST, WRONG_SENDER.formatted(CLIENT_ID, sender.getValue()));
		}
		if (!CLIENT_ID.equals(report.getProcessService())) {
			throw Problem.valueOf(BAD_REQUEST, WRONG_PROCESS_SERVICE.formatted(report.getProcessService(), CLIENT_ID));
		}
	}

	private static void verifySortableActivityProperties(final Pageable pageable) {
		pageable.getSort().stream()
			.map(Sort.Order::getProperty)
			.filter(property -> !SORTABLE_ACTIVITY_PROPERTIES.contains(property))
			.findFirst()
			.ifPresent(property -> {
				throw Problem.valueOf(BAD_REQUEST, UNSORTABLE_ACTIVITY_PROPERTY.formatted(property, String.join(", ", SORTABLE_ACTIVITY_PROPERTIES)));
			});
	}

	private static void verifyBelongsToErrand(final ErrandProcessEntity entity, final String errandId) {
		if (!errandId.equals(entity.getErrandId())) {
			throw Problem.valueOf(CONFLICT, INSTANCE_ON_OTHER_ERRAND.formatted(entity.getProcessInstanceId(), errandId));
		}
	}

	private static void verifySameProcessKey(final ErrandProcessEntity entity, final ErrandProcessReport report) {
		if (!entity.getProcessKey().equals(report.getProcessKey())) {
			throw Problem.valueOf(CONFLICT, OTHER_PROCESS_KEY.formatted(entity.getErrandId(), report.getProcessKey()));
		}
	}

	private static void verifySameProcessKeyAsErrand(final List<ErrandProcessEntity> instances, final String errandId, final String processKey) {
		if (instances.stream().anyMatch(instance -> !instance.getProcessKey().equals(processKey))) {
			throw Problem.valueOf(CONFLICT, OTHER_PROCESS_KEY.formatted(errandId, processKey));
		}
	}

	/** An errand whose process failed may still be given a new instance; one whose process completed may not. */
	private static void verifyProcessLifeNotOver(final List<ErrandProcessEntity> instances, final String errandId) {
		if (hasCompletedProcess(instances)) {
			throw Problem.valueOf(CONFLICT, PROCESS_LIFE_OVER.formatted(errandId));
		}
	}

	/** A report of FAILED is taken while another instance lives on. */
	private static void verifyNoOtherLiveInstance(final List<ErrandProcessEntity> instances, final String errandId, final String processInstanceId,
		final ErrandProcessReport report) {
		if (FAILED == toProcessStatus(report)) {
			return;
		}
		instances.stream()
			.filter(ErrandProcessEntity::isLive)
			.filter(instance -> !Objects.equals(instance.getProcessInstanceId(), processInstanceId))
			.findFirst()
			.ifPresent(live -> {
				throw Problem.valueOf(CONFLICT, OTHER_LIVE_INSTANCE.formatted(errandId, live.getProcessInstanceId()));
			});
	}

	private static boolean hasCompletedProcess(final List<ErrandProcessEntity> instances) {
		return instances.stream().anyMatch(instance -> COMPLETED == instance.getProcessStatus());
	}

	/**
	 * Whether a report leaves the instance as it is: a completed one by anything but COMPLETED, a failed one likewise once
	 * another has completed.
	 */
	private boolean isSettled(final ErrandProcessEntity existing, final ErrandProcessReport report) {
		final var reported = toProcessStatus(report);
		return switch (existing.getProcessStatus()) {
			case COMPLETED -> COMPLETED != reported;
			case FAILED -> FAILED != reported && hasCompletedProcess(processRepository.findByErrandIdOrderByCreatedDesc(existing.getErrandId()));
			case RUNNING, WAITING, RETRYING -> false;
		};
	}

	/**
	 * Notes which external task works on the instance: RUNNING takes the place, a later report from the same task empties
	 * it. Answers the task that already stood there when another one reports RUNNING, or null.
	 */
	private static String trackOutstandingTask(final ErrandProcessEntity entity, final ErrandProcessReport report) {
		final var reporting = report.getExternalTaskId();
		final var outstanding = entity.getOutstandingExternalTaskId();

		if (isNull(reporting)) {
			return null;
		}
		if (RUNNING == toProcessStatus(report) && !reporting.equals(outstanding)) {
			entity.setOutstandingExternalTaskId(reporting);
			return outstanding;
		}
		if (reporting.equals(outstanding)) {
			entity.setOutstandingExternalTaskId(null);
		}
		return null;
	}

	/** Logs every occurrence, and writes the activity once per instance. */
	private void logConcurrentTasks(final ErrandProcessEntity process, final String errandId, final String externalTaskId, final String displacedTaskId) {
		LOG.warn("Concurrent external tasks on process instance '{}' of errand '{}': task '{}' reported RUNNING while task '{}' was still working",
			sanitizeForLogging(process.getProcessInstanceId()), sanitizeForLogging(errandId), sanitizeForLogging(externalTaskId), sanitizeForLogging(displacedTaskId));

		if (activityRepository.existsByErrandProcessIdAndActivityType(process.getId(), CONCURRENCY_ACTIVITY_TYPE)) {
			return;
		}
		activityRepository.save(ErrandProcessActivityEntity.create()
			.withErrandProcessId(process.getId())
			.withErrandId(errandId)
			.withExternalTaskId(externalTaskId)
			.withActivityType(CONCURRENCY_ACTIVITY_TYPE)
			.withSeverity(WARN)
			.withMessage(CONCURRENT_TASKS_DETECTED.formatted(externalTaskId, displacedTaskId))
			.withErrorCode(CONCURRENT_TASKS_ERROR_CODE)
			.withOccurredAt(OffsetDateTime.now(clock).truncatedTo(MICROS)));
	}

	/**
	 * Appends the activities of a report. An entry already logged for the same instance, external task and activity id,
	 * or repeated within the report, is left out; entries without an external task id or activity id are always appended.
	 */
	private void storeActivities(final ErrandProcessEntity process, final String errandId, final ErrandProcessReport report) {
		final var activities = ofNullable(report.getActivities()).orElse(emptyList());
		if (activities.isEmpty()) {
			return;
		}

		final var externalTaskId = report.getExternalTaskId();
		final var alreadyLogged = new HashSet<String>();
		if (nonNull(externalTaskId)) {
			activityRepository.findByErrandProcessIdAndExternalTaskId(process.getId(), externalTaskId).stream()
				.map(ErrandProcessActivityEntity::getActivityId)
				.filter(Objects::nonNull)
				.forEach(alreadyLogged::add);
		}

		activityRepository.saveAll(activities.stream()
			.filter(activity -> isNull(externalTaskId) || isNull(activity.getActivityId()) || alreadyLogged.add(activity.getActivityId()))
			.map(activity -> toErrandProcessActivityEntity(process.getId(), errandId, externalTaskId, activity))
			.toList());
	}

	/**
	 * Replaces what the instance waits for with the signals of the report; none reported means none awaited. A name still
	 * awaited keeps its row, brought up to date with the label and order of the report; the same name twice is one signal.
	 */
	private List<ErrandProcessSignalEntity> replaceAwaitingSignals(final ErrandProcessEntity process, final List<ErrandProcessSignalEntity> stored,
		final ErrandProcessReport report) {
		final var reusable = stored.stream().collect(Collectors.toMap(ErrandProcessSignalEntity::getName, identity()));
		final var awaited = new LinkedHashMap<String, ErrandProcessSignalEntity>();

		ofNullable(report.getAwaitingSignals()).orElse(emptyList()).stream()
			.filter(signal -> !awaited.containsKey(signal.getName()))
			.forEach(signal -> awaited.put(signal.getName(), ofNullable(reusable.remove(signal.getName()))
				.orElseGet(() -> ErrandProcessSignalEntity.create().withErrandProcessId(process.getId()).withName(signal.getName()))
				.withLabel(signal.getLabel())
				.withSortOrder(awaited.size())));

		signalRepository.deleteAll(reusable.values());
		return signalRepository.saveAll(awaited.values());
	}

	private Map<String, List<ErrandProcessSignalEntity>> findSignals(final Collection<ErrandProcessEntity> instances) {
		if (instances.isEmpty()) {
			return emptyMap();
		}
		return signalRepository.findByErrandProcessIdInOrderBySortOrderAsc(instances.stream().map(ErrandProcessEntity::getId).toList()).stream()
			.collect(Collectors.groupingBy(ErrandProcessSignalEntity::getErrandProcessId));
	}

	private Map<String, String> findProcessInstanceIds(final List<ErrandProcessActivityEntity> entities) {
		final var processIds = entities.stream()
			.map(ErrandProcessActivityEntity::getErrandProcessId)
			.filter(Objects::nonNull)
			.collect(Collectors.toSet());
		if (processIds.isEmpty()) {
			return emptyMap();
		}
		return processRepository.findAllById(processIds).stream()
			.filter(entity -> nonNull(entity.getProcessInstanceId()))
			.collect(Collectors.toMap(ErrandProcessEntity::getId, ErrandProcessEntity::getProcessInstanceId));
	}
}
