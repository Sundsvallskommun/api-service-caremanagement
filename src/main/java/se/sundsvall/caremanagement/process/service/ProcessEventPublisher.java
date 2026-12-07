package se.sundsvall.caremanagement.process.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessRepository;
import se.sundsvall.caremanagement.process.integration.db.ProcessEventOutboxRepository;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessEventOutboxEntity;
import se.sundsvall.caremanagement.process.service.scheduler.ProcessEventDirectRun;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.transaction.annotation.Propagation.SUPPORTS;
import static org.springframework.util.StringUtils.hasText;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.COMPLETED;

/**
 * Writes errand events for pw-drakel to the outbox, in the caller's transaction. A row that cannot be written takes
 * the caller's change down with it, so a saved decision or withdrawal never leaves its process without the event.
 */
@Service
public class ProcessEventPublisher {

	public static final String EVENT_TYPE_CREATE = "CREATE";
	public static final String EVENT_TYPE_UPDATE = "UPDATE";
	static final String EVENT_TYPE_DELETE = "DELETE";
	static final String SUB_TYPE_ERRAND = "ERRAND";
	static final String SUB_TYPE_DECISION = "DECISION";
	static final String SUB_TYPE_WITHDRAWN = "WITHDRAWN";
	static final String SUB_TYPE_PROCESS = "PROCESS";
	public static final String DECISION_APPROVED = "APPROVED";
	public static final String DECISION_REJECTED = "REJECTED";

	private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

	private final ProcessEventOutboxRepository outboxRepository;
	private final ErrandProcessRepository processRepository;
	private final ProcessEventDirectRun directRun;

	ProcessEventPublisher(final ProcessEventOutboxRepository outboxRepository, final ErrandProcessRepository processRepository, final ProcessEventDirectRun directRun) {
		this.outboxRepository = outboxRepository;
		this.processRepository = processRepository;
		this.directRun = directRun;
	}

	/**
	 * A process start for the errand; pw-drakel starts nothing when one already runs. A start is not allowed once a
	 * process of the errand has completed.
	 */
	@Transactional(propagation = SUPPORTS)
	public void publishStart(final String municipalityId, final String namespace, final String errandId, final String processKey, final ProcessStartVariables startVariables) {
		requireText(processKey, "processKey");
		publish(toRow(municipalityId, namespace, errandId, EVENT_TYPE_CREATE, SUB_TYPE_ERRAND)
			.withProcessKey(processKey)
			.withStartAllowed(!processRepository.existsByErrandIdAndProcessStatus(errandId, COMPLETED))
			.withStartVariables(JSON_MAPPER.writeValueAsString(startVariables)));
	}

	/** The caseworker's decision, {@link #DECISION_APPROVED} or {@link #DECISION_REJECTED}. */
	@Transactional(propagation = SUPPORTS)
	public void publishDecision(final String municipalityId, final String namespace, final String errandId, final String decision) {
		if (!DECISION_APPROVED.equals(decision) && !DECISION_REJECTED.equals(decision)) {
			throw new IllegalArgumentException("decision must be " + DECISION_APPROVED + " or " + DECISION_REJECTED + ", was " + decision);
		}
		publish(toRow(municipalityId, namespace, errandId, EVENT_TYPE_UPDATE, SUB_TYPE_DECISION).withDecision(decision));
	}

	@Transactional(propagation = SUPPORTS)
	public void publishWithdrawal(final String municipalityId, final String namespace, final String errandId) {
		publish(toRow(municipalityId, namespace, errandId, EVENT_TYPE_UPDATE, SUB_TYPE_WITHDRAWN));
	}

	/** Asks the failed process to start again: pw-drakel gives each step out of retries one more attempt. */
	@Transactional(propagation = SUPPORTS)
	public void publishProcessRetry(final String municipalityId, final String namespace, final String errandId) {
		publish(toRow(municipalityId, namespace, errandId, EVENT_TYPE_UPDATE, SUB_TYPE_PROCESS));
	}

	/** The errand was deleted. */
	@Transactional(propagation = SUPPORTS)
	public void publishDeletion(final String municipalityId, final String namespace, final String errandId) {
		publish(toRow(municipalityId, namespace, errandId, EVENT_TYPE_DELETE, SUB_TYPE_ERRAND));
	}

	/** Whether a process start was ever written for the errand, delivered or not. */
	public boolean hasStartEvent(final String errandId) {
		return outboxRepository.existsByErrandIdAndEventType(errandId, EVENT_TYPE_CREATE);
	}

	private static ProcessEventOutboxEntity toRow(final String municipalityId, final String namespace, final String errandId, final String eventType, final String eventSubType) {
		return ProcessEventOutboxEntity.create()
			.withMunicipalityId(municipalityId)
			.withNamespace(namespace)
			.withErrandId(errandId)
			.withEventType(eventType)
			.withEventSubType(eventSubType)
			.withStartAllowed(false);
	}

	private void publish(final ProcessEventOutboxEntity row) {
		outboxRepository.save(row);
		relayAfterCommit(row.getErrandId());
	}

	private static void requireText(final String value, final String name) {
		if (!hasText(value)) {
			throw new IllegalArgumentException(name + " must not be blank");
		}
	}

	/** Once per errand and transaction; without a synchronised transaction the rows are already committed. */
	private void relayAfterCommit(final String errandId) {
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			directRun.relayAfterCommit(errandId);
			return;
		}
		final var relay = new RelayAfterCommit(errandId, directRun);
		if (!TransactionSynchronizationManager.getSynchronizations().contains(relay)) {
			TransactionSynchronizationManager.registerSynchronization(relay);
		}
	}

	private record RelayAfterCommit(String errandId, ProcessEventDirectRun directRun)
		implements
		TransactionSynchronization {

		@Override
		public void afterCommit() {
			directRun.relayAfterCommit(errandId);
		}
	}
}
