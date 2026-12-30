package se.sundsvall.caremanagement.types.financialassistance.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.lifecare.service.ActualisationService;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;

import static org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

@Service
public class LifecareServiceIdService {

	private static final Logger LOG = LoggerFactory.getLogger(LifecareServiceIdService.class);

	private final FinancialAssistanceRepository financialAssistanceRepository;
	private final HouseholdPartyService householdPartyService;
	private final ActualisationService actualisationService;

	LifecareServiceIdService(final FinancialAssistanceRepository financialAssistanceRepository, final HouseholdPartyService householdPartyService,
		final ActualisationService actualisationService) {
		this.financialAssistanceRepository = financialAssistanceRepository;
		this.householdPartyService = householdPartyService;
		this.actualisationService = actualisationService;
	}

	// Outside any transaction: a failed lookup would mark the caller's transaction rollback-only and fail its commit,
	// although the failure is caught.
	@Transactional(propagation = NOT_SUPPORTED)
	public Integer currentOrResolve(final String municipalityId, final String namespace, final String errandId) {
		final var entity = financialAssistanceRepository.findByErrandId(errandId).orElse(null);
		if (entity == null) {
			return null;
		}
		if (entity.getLifecareServiceId() != null) {
			return entity.getLifecareServiceId();
		}

		try {
			final var resolved = householdPartyService.household(municipalityId, namespace, errandId).applicantPartyId()
				.filter(StringUtils::hasText)
				.flatMap(personId -> actualisationService.findFinancialAssistanceServiceId(municipalityId, errandId, personId));
			// A targeted update, not a save of the entity read above: the lookup takes seconds, and that stale copy would write
			// null over a calculation or decision linked meanwhile.
			resolved.ifPresent(serviceId -> financialAssistanceRepository.linkLifecareServiceIfAbsent(errandId, serviceId));
			return resolved.orElse(null);
		} catch (final RuntimeException e) {
			// The exception type only: the lookup's messages may carry the personal number.
			LOG.warn("Could not look up the Lifecare insats for errand {} ({}); the next read tries again", sanitizeForLogging(errandId), e.getClass().getSimpleName());
			return null;
		}
	}
}
