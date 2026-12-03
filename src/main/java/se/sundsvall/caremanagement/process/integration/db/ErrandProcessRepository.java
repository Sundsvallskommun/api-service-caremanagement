package se.sundsvall.caremanagement.process.integration.db;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus;

@Transactional
@CircuitBreaker(name = "errandProcessRepository")
public interface ErrandProcessRepository extends JpaRepository<ErrandProcessEntity, String> {

	List<ErrandProcessEntity> findByErrandIdOrderByCreatedDesc(String errandId);

	Optional<ErrandProcessEntity> findByProcessInstanceId(String processInstanceId);

	Optional<ErrandProcessEntity> findByProcessInstanceIdAndErrandId(String processInstanceId, String errandId);

	boolean existsByErrandIdAndProcessStatus(String errandId, ProcessStatus processStatus);
}
