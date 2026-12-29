package se.sundsvall.caremanagement.types.financialassistance.integration.db;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;

@CircuitBreaker(name = "financialAssistanceRepository")
public interface FinancialAssistanceRepository extends JpaRepository<FinancialAssistanceEntity, String> {

	Optional<FinancialAssistanceEntity> findByErrandId(String errandId);

	// For callers that read the payment ids after the transaction has ended.
	@EntityGraph(attributePaths = "lifecarePaymentIds")
	Optional<FinancialAssistanceEntity> findWithLifecarePaymentIdsByErrandId(String errandId);

	// Locked so two concurrent finalizes cannot both pass the not-yet-finalized check.
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select fa from FinancialAssistanceEntity fa where fa.errandId = :errandId")
	Optional<FinancialAssistanceEntity> findByErrandIdForUpdate(@Param("errandId") String errandId);

	@Query("""
		select distinct fa.errandId from FinancialAssistanceEntity fa
		join fa.persons p
		where p.partyId = :partyId
		""")
	List<String> findErrandIdsByPartyId(@Param("partyId") String partyId);

	@Query("""
		select distinct p from FinancialAssistanceEntity fa
		join fa.lifecarePaymentIds p
		where p in :lifecarePaymentIds and fa.errandId <> :errandId
		""")
	List<String> findLifecarePaymentIdsLinkedElsewhere(@Param("lifecarePaymentIds") Collection<String> lifecarePaymentIds, @Param("errandId") String errandId);

	// Targeted updates rather than entity saves, so a slow writer cannot put stale values over links made meanwhile.
	// Two writers may race to link; the one that gets 0 lost.
	@Modifying
	@Transactional
	@Query("""
		update FinancialAssistanceEntity fa set fa.lifecareCalculationId = :lifecareCalculationId
		where fa.errandId = :errandId and fa.lifecareCalculationId is null
		""")
	int linkLifecareCalculationIfAbsent(@Param("errandId") String errandId, @Param("lifecareCalculationId") Integer lifecareCalculationId);

	@Modifying
	@Transactional
	@Query("""
		update FinancialAssistanceEntity fa set fa.lifecareDecisionId = :lifecareDecisionId
		where fa.errandId = :errandId and fa.lifecareDecisionId is null
		""")
	int linkLifecareDecisionIfAbsent(@Param("errandId") String errandId, @Param("lifecareDecisionId") Integer lifecareDecisionId);

	@Modifying
	@Transactional
	@Query("""
		update FinancialAssistanceEntity fa set fa.lifecareServiceId = :lifecareServiceId
		where fa.errandId = :errandId and fa.lifecareServiceId is null
		""")
	int linkLifecareServiceIfAbsent(@Param("errandId") String errandId, @Param("lifecareServiceId") Integer lifecareServiceId);

	@Modifying
	@Transactional
	@Query("update FinancialAssistanceEntity fa set fa.lifecareServiceId = :lifecareServiceId where fa.errandId = :errandId")
	int updateLifecareServiceId(@Param("errandId") String errandId, @Param("lifecareServiceId") Integer lifecareServiceId);

	// Not a read-modify-write of the list, so concurrent registrations cannot drop each other's link.
	@Modifying
	@Transactional
	@Query(value = "insert ignore into errand_fa_lifecare_payment (errand_id, lifecare_payment_id) values (:errandId, :paymentId)", nativeQuery = true)
	void linkPaymentIfAbsent(@Param("errandId") String errandId, @Param("paymentId") String paymentId);

	// A locking read sees links committed after this transaction's snapshot.
	@Query(value = "select lifecare_payment_id from errand_fa_lifecare_payment where errand_id = :errandId for update", nativeQuery = true)
	List<String> findLinkedPaymentIdsForUpdate(@Param("errandId") String errandId);
}
