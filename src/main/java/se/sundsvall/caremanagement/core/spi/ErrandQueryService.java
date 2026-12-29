package se.sundsvall.caremanagement.core.spi;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.core.api.model.Errand;
import se.sundsvall.caremanagement.core.integration.db.ErrandRepository;
import se.sundsvall.caremanagement.core.service.mapper.ErrandMapper;

import static se.sundsvall.caremanagement.core.integration.db.specification.ErrandSpecification.selection;
import static se.sundsvall.caremanagement.core.service.mapper.ErrandMapper.toErrandList;

@Service
public class ErrandQueryService {

	private final ErrandRepository errandRepository;

	ErrandQueryService(final ErrandRepository errandRepository) {
		this.errandRepository = errandRepository;
	}

	@Transactional(readOnly = true)
	public Optional<Errand> findErrand(final String municipalityId, final String namespace, final String errandId) {
		return errandRepository.findByIdAndNamespaceAndMunicipalityId(errandId, namespace, municipalityId)
			.map(ErrandMapper::toErrand);
	}

	// No @Transactional of its own: the lock must last for the caller's whole check-then-write.
	public boolean existsWithLock(final String municipalityId, final String namespace, final String errandId) {
		return errandRepository.existsWithLockingByIdAndNamespaceAndMunicipalityId(errandId, namespace, municipalityId);
	}

	@Transactional(readOnly = true)
	public List<ErrandStatusView> findStatusViews(final String municipalityId, final String namespace, final String typeSlug,
		final OffsetDateTime from, final OffsetDateTime to) {
		return errandRepository.findAll(selection(namespace, municipalityId, typeSlug, from, to)).stream()
			.map(errand -> new ErrandStatusView(errand.getStatus(), errand.getAssignedUserId()))
			.toList();
	}

	@Transactional(readOnly = true)
	public List<Errand> findWithoutProcessInstance(final String municipalityId, final String namespace, final Collection<String> typeSlugs,
		final String status, final OffsetDateTime createdFrom, final OffsetDateTime createdTo) {
		return toErrandList(errandRepository.findWithoutProcessInstance(municipalityId, namespace, typeSlugs, status, createdFrom, createdTo));
	}
}
