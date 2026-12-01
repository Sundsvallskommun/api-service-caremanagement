package se.sundsvall.caremanagement.process.integration.db;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessActivityEntity;

@Transactional
@CircuitBreaker(name = "errandProcessActivityRepository")
public interface ErrandProcessActivityRepository extends JpaRepository<ErrandProcessActivityEntity, String> {

	Page<ErrandProcessActivityEntity> findByErrandId(String errandId, Pageable pageable);

	Page<ErrandProcessActivityEntity> findByErrandIdAndErrandProcessId(String errandId, String errandProcessId, Pageable pageable);

	/** What an external task already logged for an instance, read so a replayed report adds nothing. */
	List<ErrandProcessActivityEntity> findByErrandProcessIdAndExternalTaskId(String errandProcessId, String externalTaskId);

	boolean existsByErrandProcessIdAndActivityType(String errandProcessId, String activityType);

	List<ErrandProcessActivityEntity> findByCreatedBefore(OffsetDateTime createdBefore, Pageable pageable);
}
