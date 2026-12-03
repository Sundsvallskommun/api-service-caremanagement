package se.sundsvall.caremanagement.process.service.scheduler;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.caremanagement.process.integration.db.ProcessEventOutboxRepository;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessEventOutboxEntity;
import se.sundsvall.caremanagement.process.integration.pwdrakel.PwDrakelIntegration;
import se.sundsvall.caremanagement.process.integration.pwdrakel.PwDrakelUnavailableException;

import static java.time.temporal.ChronoUnit.MICROS;
import static java.util.Comparator.comparing;
import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;
import static org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED;
import static org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW;
import static se.sundsvall.caremanagement.process.service.mapper.ProcessEventMapper.toErrandEvent;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

/**
 * Delivers the outbox to pw-drakel. An errand's rows go in the order they were written, each errand in its own
 * transaction; the first row that does not go through stops that errand until the next run, and an open circuit
 * breaker stops the run. A row taken, refused for good, or answered 409 for longer than the conflict max age is marked
 * delivered. Rows older than the max age are dropped.
 */
@Component
public class ProcessEventRelay {

	private static final Logger LOG = LoggerFactory.getLogger(ProcessEventRelay.class);
	private static final Sort OLDEST_FIRST = Sort.by("created", "id");
	private static final String STALE_BACKLOG = "the oldest undelivered process event was written at %s, which is more than %s ago";

	private final ProcessEventOutboxRepository outboxRepository;
	private final PwDrakelIntegration pwDrakelIntegration;
	private final ProcessEventRelayProperties properties;
	private final TransactionTemplate transactionTemplate;
	private final Clock clock;

	ProcessEventRelay(final ProcessEventOutboxRepository outboxRepository, final PwDrakelIntegration pwDrakelIntegration, final ProcessEventRelayProperties properties,
		final PlatformTransactionManager transactionManager, final Clock clock) {
		this.outboxRepository = outboxRepository;
		this.pwDrakelIntegration = pwDrakelIntegration;
		this.properties = properties;
		this.transactionTemplate = new TransactionTemplate(transactionManager);
		this.transactionTemplate.setPropagationBehavior(PROPAGATION_REQUIRES_NEW);
		this.transactionTemplate.setIsolationLevel(ISOLATION_READ_COMMITTED);
		this.clock = clock;
	}

	public void relay() {
		dropAllAgedOut();

		final var createdBefore = OffsetDateTime.now(clock).minus(properties.transactionBuffer());
		final var failed = new HashSet<String>();
		var tried = 0;

		while (tried < properties.batchSize()) {
			final var limit = properties.batchSize() - tried;
			final var rows = findOldestUndelivered(createdBefore, failed, limit);
			final var groups = rows.stream()
				.collect(groupingBy(ProcessEventOutboxEntity::getErrandId, LinkedHashMap::new, mapping(ProcessEventOutboxEntity::getId, toList())));

			for (final var group : groups.entrySet()) {
				final var outcome = deliverOrLeaveForNextRun(group.getKey(), group.getValue());
				switch (outcome.delivery()) {
					case CIRCUIT_OPEN -> {
						LOG.warn("Leaving the rest of the run to the next one, since the circuit breaker of pw-drakel is open");
						return;
					}
					case LEFT_FOR_NEXT_RUN -> {
						failed.add(group.getKey());
						tried += Math.max(1, outcome.tried());
					}
					case DELIVERED -> tried += group.getValue().size();
				}
			}

			if (rows.size() < limit) {
				return;
			}
		}
	}

	/**
	 * Delivers the waiting rows of one errand, for a direct run after a commit. Throws what stopped the delivery.
	 */
	public void relayErrand(final String errandId) {
		final var rows = outboxRepository.findByErrandIdAndDeliveredAtIsNullAndCreatedAfterOrderByCreatedAscIdAsc(errandId,
			OffsetDateTime.now(clock).minus(properties.maxAge()), PageRequest.of(0, properties.batchSize()));
		if (rows.isEmpty()) {
			return;
		}
		ofNullable(deliverGroup(rows.stream().map(ProcessEventOutboxEntity::getId).toList()).failure())
			.ifPresent(failure -> {
				throw failure;
			});
	}

	/** Why the relay is unhealthy, when the oldest waiting row is older than allowed. */
	public Optional<String> findHealthFault() {
		final var limit = OffsetDateTime.now(clock).minus(properties.unhealthyAfter());
		return outboxRepository.findFirstByDeliveredAtIsNullOrderByCreatedAsc()
			.map(ProcessEventOutboxEntity::getCreated)
			.filter(created -> created.isBefore(limit))
			.map(created -> STALE_BACKLOG.formatted(created, properties.unhealthyAfter()));
	}

	private List<ProcessEventOutboxEntity> findOldestUndelivered(final OffsetDateTime createdBefore, final Set<String> failed, final int limit) {
		final var page = PageRequest.of(0, limit, OLDEST_FIRST);
		if (failed.isEmpty()) {
			return outboxRepository.findByDeliveredAtIsNullAndCreatedBefore(createdBefore, page);
		}
		return outboxRepository.findByDeliveredAtIsNullAndCreatedBeforeAndErrandIdNotIn(createdBefore, failed, page);
	}

	private GroupOutcome deliverOrLeaveForNextRun(final String errandId, final List<String> rowIds) {
		final GroupDelivery delivery;
		try {
			delivery = deliverGroup(rowIds);
		} catch (final RuntimeException e) {
			LOG.error("Could not deliver {} process events for errand {}; they are left for the next run", rowIds.size(), sanitizeForLogging(errandId), e);
			return new GroupOutcome(Delivery.LEFT_FOR_NEXT_RUN, 0);
		}

		return switch (delivery.failure()) {
			case null -> new GroupOutcome(Delivery.DELIVERED, delivery.tried());
			case final PwDrakelUnavailableException e when e.isCircuitOpen() -> new GroupOutcome(Delivery.CIRCUIT_OPEN, delivery.tried());
			case final PwDrakelUnavailableException e -> {
				LOG.warn("Process events for errand {} did not reach pw-drakel and are left for the next run: {}", sanitizeForLogging(errandId), e.getMessage());
				yield new GroupOutcome(Delivery.LEFT_FOR_NEXT_RUN, delivery.tried());
			}
			default -> {
				LOG.error("Could not deliver process events for errand {}; they are left for the next run", sanitizeForLogging(errandId), delivery.failure());
				yield new GroupOutcome(Delivery.LEFT_FOR_NEXT_RUN, delivery.tried());
			}
		};
	}

	private GroupDelivery deliverGroup(final Collection<String> rowIds) {
		return transactionTemplate.execute(_ -> {
			final var deliveredAt = OffsetDateTime.now(clock).truncatedTo(MICROS);
			var tried = 0;
			for (final var row : sortOldestFirst(outboxRepository.findByIdInAndDeliveredAtIsNull(rowIds))) {
				tried++;
				try {
					pwDrakelIntegration.sendErrandEvent(row.getMunicipalityId(), row.getNamespace(), toErrandEvent(row));
				} catch (final PwDrakelUnavailableException e) {
					if (!isConflictPastMaxAge(e, row)) {
						return new GroupDelivery(tried, e);
					}
					LOG.error("Giving up process event {} {} {} for errand {}: pw-drakel has answered 409 since it was written at {}, more than {} ago",
						row.getId(), row.getEventType(), row.getEventSubType(), row.getErrandId(), row.getCreated(), properties.conflictMaxAge());
				} catch (final RuntimeException e) {
					return new GroupDelivery(tried, e);
				}
				row.setDeliveredAt(deliveredAt);
			}
			return new GroupDelivery(tried, null);
		});
	}

	private void dropAllAgedOut() {
		final var createdBefore = OffsetDateTime.now(clock).minus(properties.maxAge());
		int dropped;
		do {
			dropped = dropAgedOut(createdBefore);
		} while (dropped == properties.batchSize());
	}

	private int dropAgedOut(final OffsetDateTime createdBefore) {
		return ofNullable(transactionTemplate.execute(_ -> {
			final var agedOut = outboxRepository.findByDeliveredAtIsNullAndCreatedBefore(createdBefore, PageRequest.of(0, properties.batchSize(), OLDEST_FIRST));
			if (agedOut.isEmpty()) {
				return 0;
			}
			final var rows = outboxRepository.findByIdInAndDeliveredAtIsNull(agedOut.stream().map(ProcessEventOutboxEntity::getId).toList());
			rows.forEach(row -> LOG.error("Dropping process event {} for errand {} undelivered, written at {}: pw-drakel was never told about this {} {}",
				row.getId(), row.getErrandId(), row.getCreated(), row.getEventType(), row.getEventSubType()));
			outboxRepository.deleteAllByIdInBatch(rows.stream().map(ProcessEventOutboxEntity::getId).toList());
			return rows.size();
		})).orElse(0);
	}

	private boolean isConflictPastMaxAge(final PwDrakelUnavailableException failure, final ProcessEventOutboxEntity row) {
		return failure.isConflict() && row.getCreated().isBefore(OffsetDateTime.now(clock).minus(properties.conflictMaxAge()));
	}

	/** Ordered here rather than in the locking query, which would otherwise lock the gap new rows are written into. */
	private static List<ProcessEventOutboxEntity> sortOldestFirst(final List<ProcessEventOutboxEntity> rows) {
		return rows.stream()
			.sorted(comparing(ProcessEventOutboxEntity::getCreated).thenComparing(ProcessEventOutboxEntity::getId))
			.toList();
	}

	private enum Delivery {
		DELIVERED,
		LEFT_FOR_NEXT_RUN,
		CIRCUIT_OPEN
	}

	private record GroupDelivery(int tried, RuntimeException failure) {}

	private record GroupOutcome(Delivery delivery, int tried) {}
}
