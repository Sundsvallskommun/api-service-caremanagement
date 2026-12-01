package se.sundsvall.caremanagement.process.integration.db;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessSignalEntity;

@Transactional
@CircuitBreaker(name = "errandProcessSignalRepository")
public interface ErrandProcessSignalRepository extends JpaRepository<ErrandProcessSignalEntity, String> {

	List<ErrandProcessSignalEntity> findByErrandProcessIdOrderBySortOrderAsc(String errandProcessId);

	List<ErrandProcessSignalEntity> findByErrandProcessIdInOrderBySortOrderAsc(Collection<String> errandProcessIds);
}
