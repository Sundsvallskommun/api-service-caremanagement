package se.sundsvall.caremanagement.process.integration.db;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessEventOutboxEntity;

import static jakarta.persistence.LockModeType.PESSIMISTIC_WRITE;

@Transactional
@CircuitBreaker(name = "processEventOutboxRepository")
public interface ProcessEventOutboxRepository extends JpaRepository<ProcessEventOutboxEntity, String> {

	/** Waiting rows written before {@code createdBefore}, which leaves rows of a transaction still committing alone. */
	List<ProcessEventOutboxEntity> findByDeliveredAtIsNullAndCreatedBefore(OffsetDateTime createdBefore, Pageable pageable);

	/** The same rows, leaving out the errands a run has already failed to deliver. {@code errandIds} must not be empty. */
	List<ProcessEventOutboxEntity> findByDeliveredAtIsNullAndCreatedBeforeAndErrandIdNotIn(OffsetDateTime createdBefore, Collection<String> errandIds, Pageable pageable);

	/** The waiting rows of one errand newer than the age limit, oldest first, for a direct run. */
	List<ProcessEventOutboxEntity> findByErrandIdAndDeliveredAtIsNullAndCreatedAfterOrderByCreatedAscIdAsc(String errandId, OffsetDateTime createdAfter, Pageable pageable);

	/**
	 * Rows read again under a write lock, keeping those still waiting. A second run reaching for the same rows waits for
	 * the first to commit and then finds them delivered.
	 */
	@Lock(PESSIMISTIC_WRITE)
	List<ProcessEventOutboxEntity> findByIdInAndDeliveredAtIsNull(Collection<String> ids);

	/** Waiting rows written before {@code createdBefore}: the rows that have aged out. */
	List<ProcessEventOutboxEntity> findByDeliveredAtIsNullAndCreatedBeforeOrderByCreatedAscIdAsc(OffsetDateTime createdBefore, Pageable pageable);

	List<ProcessEventOutboxEntity> findByDeliveredAtBefore(OffsetDateTime deliveredBefore, Pageable pageable);

	Optional<ProcessEventOutboxEntity> findFirstByDeliveredAtIsNullOrderByCreatedAsc();

	boolean existsByErrandIdAndEventType(String errandId, String eventType);
}
