package se.sundsvall.caremanagement.process.service.scheduler;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessActivityRepository;
import se.sundsvall.caremanagement.process.integration.db.ProcessEventOutboxRepository;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessActivityEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessEventOutboxEntity;

/**
 * Removes delivered outbox rows and process activities once they are older than their retention. Waiting outbox rows
 * are the relay's to drop.
 */
@Component
class ProcessEventCleanup {

	private final ProcessEventOutboxRepository outboxRepository;
	private final ErrandProcessActivityRepository activityRepository;
	private final ProcessEventCleanupProperties properties;
	private final Clock clock;

	ProcessEventCleanup(final ProcessEventOutboxRepository outboxRepository, final ErrandProcessActivityRepository activityRepository,
		final ProcessEventCleanupProperties properties, final Clock clock) {
		this.outboxRepository = outboxRepository;
		this.activityRepository = activityRepository;
		this.properties = properties;
		this.clock = clock;
	}

	int removeDelivered() {
		final var deliveredBefore = OffsetDateTime.now(clock).minus(properties.deliveredRetention());
		return removeInBatches(() -> outboxRepository.findByDeliveredAtBefore(deliveredBefore, PageRequest.of(0, properties.batchSize())).stream()
			.map(ProcessEventOutboxEntity::getId)
			.toList(), outboxRepository::deleteAllByIdInBatch);
	}

	int removeExpiredActivities() {
		final var createdBefore = OffsetDateTime.now(clock).minus(properties.activityRetention());
		return removeInBatches(() -> activityRepository.findByCreatedBefore(createdBefore, PageRequest.of(0, properties.batchSize())).stream()
			.map(ErrandProcessActivityEntity::getId)
			.toList(), activityRepository::deleteAllByIdInBatch);
	}

	private int removeInBatches(final Supplier<List<String>> findBatch, final Consumer<List<String>> deleteBatch) {
		var removed = 0;
		int batch;
		do {
			final var ids = findBatch.get();
			deleteBatch.accept(ids);
			batch = ids.size();
			removed += batch;
		} while (batch == properties.batchSize());
		return removed;
	}
}
