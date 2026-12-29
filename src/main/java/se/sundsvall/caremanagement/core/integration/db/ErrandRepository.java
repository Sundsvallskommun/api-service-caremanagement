package se.sundsvall.caremanagement.core.integration.db;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import se.sundsvall.caremanagement.core.integration.db.model.ErrandEntity;

@CircuitBreaker(name = "errandRepository")
public interface ErrandRepository extends JpaRepository<ErrandEntity, String>, JpaSpecificationExecutor<ErrandEntity> {

	boolean existsByIdAndNamespaceAndMunicipalityId(String id, String namespace, String municipalityId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	boolean existsWithLockingByIdAndNamespaceAndMunicipalityId(String id, String namespace, String municipalityId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<ErrandEntity> findWithLockingById(String id);

	Optional<ErrandEntity> findByIdAndNamespaceAndMunicipalityId(String id, String namespace, String municipalityId);

	List<ErrandEntity> findByMunicipalityIdAndNamespaceAndStatusAndTouchedLessThanEqual(String municipalityId, String namespace, String status, OffsetDateTime cutoff);

	@Query("""
		select e from ErrandEntity e
		where e.municipalityId = :municipalityId and e.namespace = :namespace and e.status = :status
		  and e.typeSlug in :typeSlugs and e.processInstanceId is null
		  and e.created between :createdFrom and :createdTo
		order by e.created
		""")
	List<ErrandEntity> findWithoutProcessInstance(@Param("municipalityId") String municipalityId, @Param("namespace") String namespace,
		@Param("typeSlugs") Collection<String> typeSlugs, @Param("status") String status,
		@Param("createdFrom") OffsetDateTime createdFrom, @Param("createdTo") OffsetDateTime createdTo);

	// A bulk update on purpose: it skips @PreUpdate, so a stakeholder edit does not bump touched, the default sort.
	@Modifying(clearAutomatically = true)
	@Query("update ErrandEntity e set e.applicantName = :applicantName where e.id = :errandId")
	int updateApplicantName(@Param("errandId") String errandId, @Param("applicantName") String applicantName);

	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update ErrandEntity e set e.processInstanceId = :processInstanceId where e.id = :errandId and e.namespace = :namespace and e.municipalityId = :municipalityId and e.processInstanceId is null")
	int updateProcessInstanceIdWhereUnset(@Param("municipalityId") String municipalityId, @Param("namespace") String namespace, @Param("errandId") String errandId,
		@Param("processInstanceId") String processInstanceId);
}
