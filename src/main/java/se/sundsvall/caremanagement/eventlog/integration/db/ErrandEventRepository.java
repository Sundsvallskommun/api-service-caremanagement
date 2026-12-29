package se.sundsvall.caremanagement.eventlog.integration.db;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import se.sundsvall.caremanagement.eventlog.integration.db.model.ErrandEventEntity;

@CircuitBreaker(name = "errandEventRepository")
public interface ErrandEventRepository extends JpaRepository<ErrandEventEntity, String> {

	@Query("""
		select e from ErrandEventEntity e
		where e.errandId = :errandId
		  and e.municipalityId = :municipalityId
		  and e.namespace = :namespace
		  and (:action is null or lower(e.action) = lower(:action))
		  and (:actor is null or lower(e.actor) = lower(:actor))
		  and (:source is null or lower(e.source) = lower(:source))
		  and (:includeReads = true or lower(e.action) <> 'read')
		order by e.created desc
		""")
	List<ErrandEventEntity> findFiltered(@Param("municipalityId") String municipalityId, @Param("namespace") String namespace, @Param("errandId") String errandId, @Param("action") String action, @Param("actor") String actor, @Param("source") String source,
		@Param("includeReads") boolean includeReads);

	// actor is compared without lower(): the utf8mb4_general_ci collation already ignores case, and a function on
	// the column would keep MariaDB off the (actor, created) index.
	@Query("""
		select e from ErrandEventEntity e
		where e.municipalityId = :municipalityId
		  and e.namespace = :namespace
		  and e.actor = :actor
		  and (:action is null or lower(e.action) = lower(:action))
		  and (:source is null or lower(e.source) = lower(:source))
		  and (:from is null or e.created >= :from)
		  and (:to is null or e.created < :to)
		order by e.created desc
		""")
	List<ErrandEventEntity> findByActor(@Param("municipalityId") String municipalityId, @Param("namespace") String namespace, @Param("actor") String actor,
		@Param("action") String action, @Param("source") String source, @Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to, Pageable pageable);

	@Query("""
		select count(e) from ErrandEventEntity e
		where e.municipalityId = :municipalityId
		  and e.namespace = :namespace
		  and e.actor = :actor
		  and (:action is null or lower(e.action) = lower(:action))
		  and (:source is null or lower(e.source) = lower(:source))
		  and (:from is null or e.created >= :from)
		  and (:to is null or e.created < :to)
		""")
	long countByActor(@Param("municipalityId") String municipalityId, @Param("namespace") String namespace, @Param("actor") String actor,
		@Param("action") String action, @Param("source") String source, @Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

	@Query("""
		select count(e) from ErrandEventEntity e
		where e.errandId = :errandId
		  and e.municipalityId = :municipalityId
		  and e.namespace = :namespace
		  and (:action is null or lower(e.action) = lower(:action))
		  and (:actor is null or lower(e.actor) = lower(:actor))
		  and (:source is null or lower(e.source) = lower(:source))
		  and (:includeReads = true or lower(e.action) <> 'read')
		""")
	long countFiltered(@Param("municipalityId") String municipalityId, @Param("namespace") String namespace, @Param("errandId") String errandId, @Param("action") String action, @Param("actor") String actor, @Param("source") String source,
		@Param("includeReads") boolean includeReads);

	@Modifying
	@Query("delete from ErrandEventEntity e where e.errandId = :errandId and e.municipalityId = :municipalityId and e.namespace = :namespace")
	int deleteByErrandIdAndMunicipalityIdAndNamespace(@Param("errandId") String errandId, @Param("municipalityId") String municipalityId, @Param("namespace") String namespace);
}
