package se.sundsvall.caremanagement.process.service.mapper;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import se.sundsvall.caremanagement.process.api.model.ErrandProcess;
import se.sundsvall.caremanagement.process.api.model.ErrandProcessReport;
import se.sundsvall.caremanagement.process.api.model.ProcessActivity;
import se.sundsvall.caremanagement.process.api.model.ProcessError;
import se.sundsvall.caremanagement.process.api.model.ProcessSignal;
import se.sundsvall.caremanagement.process.integration.db.model.ActivitySeverity;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessActivityEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessSignalEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus;

import static java.util.Collections.emptyList;
import static java.util.Objects.isNull;
import static java.util.Optional.ofNullable;
import static se.sundsvall.caremanagement.process.integration.db.model.ActivitySeverity.INFO;

public final class ErrandProcessMapper {

	private ErrandProcessMapper() {}

	public static ErrandProcess toErrandProcess(final ErrandProcessEntity entity, final List<ErrandProcessSignalEntity> signals) {
		return ErrandProcess.create()
			.withId(entity.getId())
			.withProcessService(entity.getProcessService())
			.withProcessKey(entity.getProcessKey())
			.withProcessInstanceId(entity.getProcessInstanceId())
			.withProcessStatus(entity.getProcessStatus().name())
			.withCurrentActivityId(entity.getCurrentActivityId())
			.withCurrentActivityName(entity.getCurrentActivityName())
			.withStarted(entity.getStarted())
			.withEnded(entity.getEnded())
			.withError(toProcessError(entity))
			.withAwaitingSignals(toProcessSignals(entity, signals))
			.withCreated(entity.getCreated())
			.withModified(entity.getModified());
	}

	/** An instance without an entry in {@code signalsByProcessId} waits for no one. */
	public static List<ErrandProcess> toErrandProcesses(final List<ErrandProcessEntity> entities, final Map<String, List<ErrandProcessSignalEntity>> signalsByProcessId) {
		return entities.stream()
			.map(entity -> toErrandProcess(entity, signalsByProcessId.getOrDefault(entity.getId(), emptyList())))
			.toList();
	}

	/** The status has been held to the enum's names by validation before it gets here. */
	public static ProcessStatus toProcessStatus(final ErrandProcessReport report) {
		return ProcessStatus.valueOf(report.getProcessStatus());
	}

	/** A new instance with everything but the state, which {@link ErrandProcessEntity#applyStatus} owns. */
	public static ErrandProcessEntity toErrandProcessEntity(final String municipalityId, final String namespace, final String errandId, final String processInstanceId,
		final ErrandProcessReport report) {
		return ErrandProcessEntity.create()
			.withErrandId(errandId)
			.withMunicipalityId(municipalityId)
			.withNamespace(namespace)
			.withProcessService(report.getProcessService())
			.withProcessKey(report.getProcessKey())
			.withProcessInstanceId(processInstanceId)
			.withCurrentActivityId(report.getCurrentActivityId())
			.withCurrentActivityName(report.getCurrentActivityName())
			.withErrorCode(toErrorCode(report))
			.withErrorMessage(toErrorMessage(report))
			.withStarted(report.getStarted());
	}

	/**
	 * Lays a report over an existing instance. The activity and the error are replaced, so a report without an error clears
	 * the stored one; the start time is kept when the report leaves it out.
	 */
	public static void updateErrandProcessEntity(final ErrandProcessEntity entity, final ErrandProcessReport report, final Clock clock) {
		entity.setCurrentActivityId(report.getCurrentActivityId());
		entity.setCurrentActivityName(report.getCurrentActivityName());
		entity.setErrorCode(toErrorCode(report));
		entity.setErrorMessage(toErrorMessage(report));
		ofNullable(report.getStarted()).ifPresent(entity::setStarted);
		entity.applyStatus(toProcessStatus(report), clock);
	}

	public static ErrandProcessActivityEntity toErrandProcessActivityEntity(final String errandProcessId, final String errandId, final String externalTaskId,
		final ProcessActivity activity) {
		return ErrandProcessActivityEntity.create()
			.withErrandProcessId(errandProcessId)
			.withErrandId(errandId)
			.withExternalTaskId(externalTaskId)
			.withActivityType(activity.getActivityType())
			.withActivityId(activity.getActivityId())
			.withActivityName(activity.getActivityName())
			.withSeverity(ofNullable(activity.getSeverity()).map(ActivitySeverity::valueOf).orElse(INFO))
			.withMessage(activity.getMessage())
			.withErrorCode(activity.getErrorCode())
			.withOccurredAt(activity.getOccurredAt());
	}

	/** {@code processInstanceIdByRowId} maps the id of every process row the entries point at to its instance id. */
	public static ProcessActivity toProcessActivity(final ErrandProcessActivityEntity entity, final Map<String, String> processInstanceIdByRowId) {
		return ProcessActivity.create()
			.withId(entity.getId())
			.withProcessInstanceId(ofNullable(entity.getErrandProcessId()).map(processInstanceIdByRowId::get).orElse(null))
			.withActivityType(entity.getActivityType())
			.withActivityId(entity.getActivityId())
			.withActivityName(entity.getActivityName())
			.withSeverity(entity.getSeverity().name())
			.withMessage(entity.getMessage())
			.withErrorCode(entity.getErrorCode())
			.withOccurredAt(entity.getOccurredAt())
			.withCreated(entity.getCreated());
	}

	/** A completed instance waits for nothing, whatever rows it left behind. */
	private static List<ProcessSignal> toProcessSignals(final ErrandProcessEntity entity, final List<ErrandProcessSignalEntity> signals) {
		if (!entity.getProcessStatus().isTakingSignals()) {
			return emptyList();
		}
		return signals.stream()
			.map(signal -> ProcessSignal.create()
				.withName(signal.getName())
				.withLabel(signal.getLabel()))
			.toList();
	}

	private static ProcessError toProcessError(final ErrandProcessEntity entity) {
		if (isNull(entity.getErrorCode()) && isNull(entity.getErrorMessage())) {
			return null;
		}
		return ProcessError.create()
			.withCode(entity.getErrorCode())
			.withMessage(entity.getErrorMessage());
	}

	private static String toErrorCode(final ErrandProcessReport report) {
		return ofNullable(report.getError()).map(ProcessError::getCode).orElse(null);
	}

	private static String toErrorMessage(final ErrandProcessReport report) {
		return ofNullable(report.getError()).map(ProcessError::getMessage).orElse(null);
	}
}
