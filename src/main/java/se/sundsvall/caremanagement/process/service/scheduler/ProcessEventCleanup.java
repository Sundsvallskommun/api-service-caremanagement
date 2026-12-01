package se.sundsvall.caremanagement.process.service.scheduler;

import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.process.integration.db.ProcessEventOutboxRepository;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessEventOutboxEntity;

/** Removes delivered outbox rows once they are older than the retention. Waiting rows are the relay's to drop. */
@Component
class ProcessEventCleanup {

	private final ProcessEventOutboxRepository outboxRepository;
	private final ProcessEventCleanupProperties properties;
	private final Clock clock;

	ProcessEventCleanup(final ProcessEventOutboxRepository outboxRepository, final ProcessEventCleanupProperties properties, final Clock clock) {
		this.outboxRepository = outboxRepository;
		this.properties = properties;
		this.clock = clock;
	}

	int removeDelivered() {
		final var deliveredBefore = OffsetDateTime.now(clock).minus(properties.deliveredRetention());
		var removed = 0;
		int batch;
		do {
			final var ids = outboxRepository.findByDeliveredAtBefore(deliveredBefore, PageRequest.of(0, properties.batchSize())).stream()
				.map(ProcessEventOutboxEntity::getId)
				.toList();
			outboxRepository.deleteAllByIdInBatch(ids);
			batch = ids.size();
			removed += batch;
		} while (batch == properties.batchSize());
		return removed;
	}
}
