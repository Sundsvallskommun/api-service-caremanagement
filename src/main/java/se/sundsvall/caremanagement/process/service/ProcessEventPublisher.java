package se.sundsvall.caremanagement.process.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import se.sundsvall.caremanagement.process.integration.db.ProcessEventOutboxRepository;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessEventOutboxEntity;
import tools.jackson.databind.json.JsonMapper;

import static org.springframework.transaction.annotation.Propagation.SUPPORTS;
import static org.springframework.util.StringUtils.hasText;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

/**
 * Writes errand events for pw-drakel to the outbox, in the caller's transaction. A row that cannot be written takes
 * the caller's change down with it, so a saved decision or withdrawal never leaves its process without the event.
 */
@Service
public class ProcessEventPublisher {

	public static final String EVENT_TYPE_CREATE = "CREATE";
	public static final String EVENT_TYPE_UPDATE = "UPDATE";
	static final String SUB_TYPE_ERRAND = "ERRAND";
	static final String SUB_TYPE_DECISION = "DECISION";
	static final String SUB_TYPE_WITHDRAWN = "WITHDRAWN";
	static final String SUB_TYPE_SIGNAL = "SIGNAL";
	public static final String DECISION_APPROVED = "APPROVED";
	public static final String DECISION_REJECTED = "REJECTED";

	private static final Logger LOG = LoggerFactory.getLogger(ProcessEventPublisher.class);
	private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

	private final ProcessEventOutboxRepository outboxRepository;
	private final ApplicationEventPublisher applicationEventPublisher;

	ProcessEventPublisher(final ProcessEventOutboxRepository outboxRepository, final ApplicationEventPublisher applicationEventPublisher) {
		this.outboxRepository = outboxRepository;
		this.applicationEventPublisher = applicationEventPublisher;
	}

	/** A process start for the errand; pw-drakel starts nothing when one already runs. */
	@Transactional(propagation = SUPPORTS)
	public void publishStart(final String municipalityId, final String namespace, final String errandId, final String processKey, final ProcessStartVariables startVariables) {
		requireText(processKey, "processKey");
		publish(row(municipalityId, namespace, errandId, EVENT_TYPE_CREATE, SUB_TYPE_ERRAND)
			.withProcessKey(processKey)
			.withStartAllowed(true)
			.withStartVariables(JSON_MAPPER.writeValueAsString(startVariables)));
	}

	/** The caseworker's decision, {@link #DECISION_APPROVED} or {@link #DECISION_REJECTED}. */
	@Transactional(propagation = SUPPORTS)
	public void publishDecision(final String municipalityId, final String namespace, final String errandId, final String decision) {
		if (!DECISION_APPROVED.equals(decision) && !DECISION_REJECTED.equals(decision)) {
			throw new IllegalArgumentException("decision must be " + DECISION_APPROVED + " or " + DECISION_REJECTED + ", was " + decision);
		}
		publish(row(municipalityId, namespace, errandId, EVENT_TYPE_UPDATE, SUB_TYPE_DECISION).withDecision(decision));
	}

	@Transactional(propagation = SUPPORTS)
	public void publishWithdrawal(final String municipalityId, final String namespace, final String errandId) {
		publish(row(municipalityId, namespace, errandId, EVENT_TYPE_UPDATE, SUB_TYPE_WITHDRAWN));
	}

	@Transactional(propagation = SUPPORTS)
	public void publishSignal(final String municipalityId, final String namespace, final String errandId, final String signalName) {
		requireText(signalName, "signalName");
		publish(row(municipalityId, namespace, errandId, EVENT_TYPE_UPDATE, SUB_TYPE_SIGNAL).withSignalName(signalName));
	}

	/** Whether a process start was ever written for the errand, delivered or not. */
	public boolean hasStartEvent(final String errandId) {
		return outboxRepository.existsByErrandIdAndEventType(errandId, EVENT_TYPE_CREATE);
	}

	private static ProcessEventOutboxEntity row(final String municipalityId, final String namespace, final String errandId, final String eventType, final String eventSubType) {
		return ProcessEventOutboxEntity.create()
			.withMunicipalityId(municipalityId)
			.withNamespace(namespace)
			.withErrandId(errandId)
			.withEventType(eventType)
			.withEventSubType(eventSubType)
			.withStartAllowed(false);
	}

	private void publish(final ProcessEventOutboxEntity row) {
		try {
			outboxRepository.save(row);
		} catch (final RuntimeException e) {
			failPublication(row.getErrandId(), e);
		}
		if (isFirstRowOfTransaction(row.getErrandId())) {
			applicationEventPublisher.publishEvent(new ProcessEventWritten(row.getErrandId()));
		}
	}

	private static void requireText(final String value, final String name) {
		if (!hasText(value)) {
			throw new IllegalArgumentException(name + " must not be blank");
		}
	}

	/** Always true without a synchronised transaction. */
	private static boolean isFirstRowOfTransaction(final String errandId) {
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			return true;
		}
		final var marker = new RowWritten(errandId);
		if (TransactionSynchronizationManager.getSynchronizations().contains(marker)) {
			return false;
		}
		TransactionSynchronizationManager.registerSynchronization(marker);
		return true;
	}

	private static void failPublication(final String errandId, final RuntimeException cause) {
		if (TransactionSynchronizationManager.isActualTransactionActive()) {
			LOG.error("Could not write the process event for errand {}, so the change it reports is rolled back", sanitizeForLogging(errandId), cause);
			TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
		} else {
			LOG.error("Could not write the process event for errand {}, and there is no transaction to roll back", sanitizeForLogging(errandId), cause);
		}
		throw cause;
	}

	/** Marks in the transaction's synchronisations that a row was written for the errand. Does nothing on its own. */
	private record RowWritten(String errandId)
		implements
		TransactionSynchronization {
	}
}
