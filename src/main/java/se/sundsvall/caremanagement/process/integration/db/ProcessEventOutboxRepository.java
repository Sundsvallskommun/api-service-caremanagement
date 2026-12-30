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

	// createdBefore leaves alone the rows of a transaction that may still be committing.
	List<ProcessEventOutboxEntity> findByDeliveredAtIsNullAndCreatedBefore(OffsetDateTime createdBefore, Pageable pageable);

	List<ProcessEventOutboxEntity> findByDeliveredAtIsNullAndCreatedBeforeAndErrandIdNotIn(OffsetDateTime createdBefore, Collection<String> errandIds, Pageable pageable);

	List<ProcessEventOutboxEntity> findByErrandIdAndDeliveredAtIsNullAndCreatedAfterOrderByCreatedAscIdAsc(String errandId, OffsetDateTime createdAfter, Pageable pageable);

	// A second run reaching for the same rows waits for the first to commit and then finds them delivered.
	@Lock(PESSIMISTIC_WRITE)
	List<ProcessEventOutboxEntity> findByIdInAndDeliveredAtIsNull(Collection<String> ids);

	List<ProcessEventOutboxEntity> findByDeliveredAtBefore(OffsetDateTime deliveredBefore, Pageable pageable);

	Optional<ProcessEventOutboxEntity> findFirstByDeliveredAtIsNullOrderByCreatedAsc();

	boolean existsByErrandIdAndEventType(String errandId, String eventType);

	boolean existsByErrandIdAndEventTypeAndDeliveredAtIsNotNull(String errandId, String eventType);

	void deleteByErrandIdAndDeliveredAtIsNull(String errandId);
}
