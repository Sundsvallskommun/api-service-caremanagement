package se.sundsvall.caremanagement.core.integration.db;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import se.sundsvall.caremanagement.core.integration.db.model.ErrandNumberSequenceEntity;

@CircuitBreaker(name = "errandNumberSequenceRepository")
public interface ErrandNumberSequenceRepository extends JpaRepository<ErrandNumberSequenceEntity, Long> {

	// INSERT IGNORE: two transactions creating the first errand of a month must not fail on the unique index.
	@Modifying
	@Query(value = """
		insert ignore into errand_number_sequence
		    (municipality_id, namespace, sequence_year, sequence_month, current_value)
		values (:municipalityId, :namespace, :sequenceYear, :sequenceMonth, 0)
		""", nativeQuery = true)
	void ensureSequenceRow(@Param("municipalityId") String municipalityId, @Param("namespace") String namespace, @Param("sequenceYear") int sequenceYear, @Param("sequenceMonth") int sequenceMonth);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Optional<ErrandNumberSequenceEntity> findByMunicipalityIdAndNamespaceAndSequenceYearAndSequenceMonth(String municipalityId, String namespace, Integer sequenceYear, Integer sequenceMonth);
}
