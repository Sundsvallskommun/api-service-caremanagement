package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;
import se.sundsvall.caremanagement.types.financialassistance.service.FinancialAssistanceErrandService;
import se.sundsvall.caremanagement.types.financialassistance.service.HouseholdPartyService;
import se.sundsvall.caremanagement.types.financialassistance.service.LifecareServiceIdService;
import se.sundsvall.dept44.problem.Problem;

import static org.springframework.http.HttpStatus.CONFLICT;

/**
 * Lifecare keys come from the errand, never from the caller: a caller naming any service or person could reach any
 * client in Lifecare through the integration account.
 */
@Service
public class LifecareErrandService {

	private final ErrandService errandService;
	private final FinancialAssistanceRepository financialAssistanceRepository;
	private final FinancialAssistanceErrandService financialAssistanceErrandService;
	private final LifecareServiceIdService lifecareServiceIdService;
	private final HouseholdPartyService householdPartyService;

	LifecareErrandService(final ErrandService errandService, final FinancialAssistanceRepository financialAssistanceRepository,
		final FinancialAssistanceErrandService financialAssistanceErrandService, final LifecareServiceIdService lifecareServiceIdService,
		final HouseholdPartyService householdPartyService) {
		this.errandService = errandService;
		this.financialAssistanceRepository = financialAssistanceRepository;
		this.financialAssistanceErrandService = financialAssistanceErrandService;
		this.lifecareServiceIdService = lifecareServiceIdService;
		this.householdPartyService = householdPartyService;
	}

	public LifecareErrand load(final String municipalityId, final String namespace, final String errandId) {
		errandService.readErrand(municipalityId, namespace, errandId);
		// No transaction here, as the Lifecare calls that follow take seconds, so the payment ids are fetched with the row.
		final var entity = financialAssistanceRepository.findWithLifecarePaymentIdsByErrandId(errandId);
		final var serviceId = lifecareServiceIdService.currentOrResolve(municipalityId, namespace, errandId);
		return new LifecareErrand(municipalityId, namespace, errandId, serviceId,
			entity.map(FinancialAssistanceEntity::getLifecareCalculationId).orElse(null),
			entity.map(FinancialAssistanceEntity::getLifecareDecisionId).orElse(null),
			entity.map(FinancialAssistanceEntity::getLifecarePaymentIds).orElse(null),
			entity.map(FinancialAssistanceEntity::getPeriodYear).orElse(null),
			entity.map(FinancialAssistanceEntity::getPeriodMonth).orElse(null));
	}

	public String applicantPartyId(final LifecareErrand errand) {
		return householdPartyService.household(errand.municipalityId(), errand.namespace(), errand.errandId()).applicantPartyId()
			.filter(StringUtils::hasText)
			.orElseThrow(() -> Problem.valueOf(CONFLICT, "The errand has no applicant"));
	}

	public void linkCalculation(final LifecareErrand errand, final int calculationId) {
		financialAssistanceErrandService.linkCalculation(errand.municipalityId(), errand.namespace(), errand.errandId(), calculationId);
	}

	public void linkDecision(final LifecareErrand errand, final int decisionId) {
		financialAssistanceErrandService.linkDecision(errand.municipalityId(), errand.namespace(), errand.errandId(), decisionId);
	}

	/**
	 * An atomic insert, not a read-modify-write of the list, so two racing registrations cannot overwrite each other's
	 * link.
	 */
	public void linkPayment(final LifecareErrand errand, final String paymentId) {
		financialAssistanceRepository.linkPaymentIfAbsent(errand.errandId(), paymentId);
	}

	/** A database row lock for the caller's transaction, so it holds across careM instances. */
	public void lock(final LifecareErrand errand) {
		financialAssistanceRepository.findByErrandIdForUpdate(errand.errandId());
	}
}
