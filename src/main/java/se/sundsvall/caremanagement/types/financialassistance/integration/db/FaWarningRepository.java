package se.sundsvall.caremanagement.types.financialassistance.integration.db;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaWarningEntity;

@CircuitBreaker(name = "financialAssistanceWarningRepository")
public interface FaWarningRepository extends JpaRepository<FaWarningEntity, String> {

	List<FaWarningEntity> findByErrandId(String errandId);

	long countByErrandIdAndStatusNot(String errandId, String status);

	Optional<FaWarningEntity> findByIdAndErrandId(String id, String errandId);

	// The unique (errand_id, type, source_key) turns a concurrent duplicate into a no-op, so a warning is raised once.
	@Modifying
	@Query(value = """
		insert ignore into errand_financial_assistance_warning (id, errand_id, type, source_key, message, status, auto_resolved, created, updated)
		values (:id, :errandId, :type, :sourceKey, :message, :status, false, :now, :now)
		""", nativeQuery = true)
	void insertIgnore(@Param("id") String id, @Param("errandId") String errandId, @Param("type") String type, @Param("sourceKey") String sourceKey,
		@Param("message") String message, @Param("status") String status, @Param("now") LocalDateTime now);
}
