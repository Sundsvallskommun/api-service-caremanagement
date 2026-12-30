package se.sundsvall.caremanagement.types.financialassistance.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.decisions.service.DecisionService;
import se.sundsvall.caremanagement.process.service.ProcessEventPublisher;
import se.sundsvall.caremanagement.types.financialassistance.api.model.FinalizeRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.FinalizeResponse;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionRegistration;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FaCalculationDraftRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;
import se.sundsvall.dept44.problem.Problem;

import static java.util.Optional.ofNullable;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.util.StringUtils.hasText;
import static se.sundsvall.caremanagement.process.service.ProcessEventPublisher.DECISION_APPROVED;
import static se.sundsvall.caremanagement.process.service.ProcessEventPublisher.DECISION_REJECTED;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_AWAITING_DECISION;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_SUPPLEMENT_REQUESTED;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.outcomeCarriesAmount;
import static se.sundsvall.caremanagement.types.financialassistance.service.mapper.FinalizeMapper.DECISION_TYPE_PAYMENT;
import static se.sundsvall.caremanagement.types.financialassistance.service.mapper.FinalizeMapper.toPaymentDecision;
import static se.sundsvall.caremanagement.types.financialassistance.service.mapper.FinalizeMapper.updateEntity;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

@Service
@Transactional
public class FinancialAssistanceFinalizeService {

	private static final Logger LOG = LoggerFactory.getLogger(FinancialAssistanceFinalizeService.class);

	private static final String ERROR_NO_TYPED_ERRAND = "No financial-assistance errand for id %s";
	private static final String ERROR_NO_DECIDER = "a decision can only be recorded by an identified user - the X-Sent-By header is required";
	private static final String ERROR_NO_DECISION = "the finalize request carries no decision";
	private static final String REGISTRATION_REGISTERED = "REGISTERED";
	// SUPPLEMENT_REQUESTED too: the daily prepare can move an errand back overnight, and the caseworker decides anyway.
	private static final List<String> DECIDABLE_STATUSES = List.of(STATUS_AWAITING_DECISION, STATUS_SUPPLEMENT_REQUESTED);
	private static final String ERROR_WRONG_STATUS = "errand must be in status %s to be finalized, but is in status '%s'";
	private static final String ERROR_ALREADY_FINALIZED = "errand '%s' already carries a %s decision - it has been finalized";
	private static final String ERROR_NO_LIFECARE_DECISION = "a decision requires the beslut to be saved in Lifecare first - save it and set lifecareDecisionId on errand '%s' (PATCH .../financial-assistance/{errandId}/data) before finalizing";
	private static final String ERROR_NO_LIFECARE_CALCULATION = "a %s decision requires the normberäkning to be saved in Lifecare first - save it and set lifecareCalculationId on errand '%s' (PATCH .../financial-assistance/{errandId}/data) before finalizing";
	private static final String ERROR_PAYMENTS_ON_REJECTION = "an %s decision pays nothing, but errand '%s' is linked to Lifecare payments %s - remove them in Lifecare and clear lifecarePaymentIds before finalizing";

	private final ErrandService errandService;
	private final FinancialAssistanceRepository financialAssistanceRepository;
	private final DecisionService decisionService;
	private final ProcessEventPublisher processEventPublisher;
	private final FaCalculationDraftRepository calculationDraftRepository;

	FinancialAssistanceFinalizeService(final ErrandService errandService, final FinancialAssistanceRepository financialAssistanceRepository,
		final DecisionService decisionService, final ProcessEventPublisher processEventPublisher, final FaCalculationDraftRepository calculationDraftRepository) {
		this.errandService = errandService;
		this.financialAssistanceRepository = financialAssistanceRepository;
		this.decisionService = decisionService;
		this.processEventPublisher = processEventPublisher;
		this.calculationDraftRepository = calculationDraftRepository;
	}

	public FinalizeResponse finalizeErrand(final String municipalityId, final String namespace, final String errandId, final FinalizeRequest request, final String decidedBy) {
		// The lock is the first read, so requireNotFinalized() sees the decision of a concurrent finalize that went first.
		final var entity = financialAssistanceRepository.findByErrandIdForUpdate(errandId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, ERROR_NO_TYPED_ERRAND.formatted(errandId)));
		final var errand = errandService.readErrand(municipalityId, namespace, errandId);
		requireDecider(decidedBy);
		requireDecision(request);
		requireStatus(errand.getStatus());
		requireNotFinalized(municipalityId, namespace, errandId);
		final var outcome = request.getDecision().getOutcome();
		requireLifecareReferences(entity, errandId, outcome);

		financialAssistanceRepository.save(updateEntity(entity, request));

		final var decisionId = decisionService.create(municipalityId, namespace, errandId,
			toPaymentDecision(request, decidedBy, LocalDate.now(ZoneId.systemDefault())));
		final var lifecareId = String.valueOf(entity.getLifecareDecisionId());
		decisionService.markSyncedInLifecare(municipalityId, namespace, errandId, decisionId, lifecareId);

		purgeCalculationDraft(entity, errandId);

		publishPaymentDecision(municipalityId, namespace, errandId, outcome);

		LOG.info("Finalized errand {} with outcome {} (decision {})", sanitizeForLogging(errandId), sanitizeForLogging(outcome), sanitizeForLogging(decisionId));

		return FinalizeResponse.create()
			.withDecisionId(decisionId)
			.withCommunication(request.getCommunication())
			.withLifecareDecision(new LifecareDecisionRegistration(decisionId, REGISTRATION_REGISTERED, lifecareId, null));
	}

	private static void requireDecider(final String decidedBy) {
		if (!hasText(decidedBy)) {
			throw Problem.valueOf(BAD_REQUEST, ERROR_NO_DECIDER);
		}
	}

	private static void requireDecision(final FinalizeRequest request) {
		if (request == null || request.getDecision() == null) {
			throw Problem.valueOf(BAD_REQUEST, ERROR_NO_DECISION);
		}
	}

	private static void requireStatus(final String status) {
		if (!DECIDABLE_STATUSES.contains(status)) {
			throw Problem.valueOf(CONFLICT, ERROR_WRONG_STATUS.formatted(String.join(" or ", DECIDABLE_STATUSES), status));
		}
	}

	private void requireNotFinalized(final String municipalityId, final String namespace, final String errandId) {
		final var alreadyDecided = decisionService.readAll(municipalityId, namespace, errandId).stream()
			.anyMatch(decision -> DECISION_TYPE_PAYMENT.equals(decision.getDecisionType()));
		if (alreadyDecided) {
			throw Problem.valueOf(CONFLICT, ERROR_ALREADY_FINALIZED.formatted(errandId, DECISION_TYPE_PAYMENT));
		}
	}

	private static void requireLifecareReferences(final FinancialAssistanceEntity entity, final String errandId, final String outcome) {
		if (entity.getLifecareDecisionId() == null) {
			throw Problem.valueOf(CONFLICT, ERROR_NO_LIFECARE_DECISION.formatted(errandId));
		}
		final var lifecarePaymentIds = linkedPaymentIds(entity);
		if (!outcomeCarriesAmount(outcome)) {
			if (!lifecarePaymentIds.isEmpty()) {
				throw Problem.valueOf(CONFLICT, ERROR_PAYMENTS_ON_REJECTION.formatted(outcome, errandId, lifecarePaymentIds));
			}
			return;
		}
		// Payments are no precondition: one registered in Lifecare some other way carries no link, and the process waits
		// for payment-status before the errand is paid.
		if (entity.getLifecareCalculationId() == null) {
			throw Problem.valueOf(CONFLICT, ERROR_NO_LIFECARE_CALCULATION.formatted(outcome, errandId));
		}
	}

	private static List<String> linkedPaymentIds(final FinancialAssistanceEntity entity) {
		return ofNullable(entity.getLifecarePaymentIds()).orElseGet(List::of);
	}

	// Without a saved calculation (a rejection) the draft is the only trace of the proposal and stays.
	private void purgeCalculationDraft(final FinancialAssistanceEntity entity, final String errandId) {
		if (entity.getLifecareCalculationId() == null || !calculationDraftRepository.existsById(errandId)) {
			return;
		}
		calculationDraftRepository.deleteById(errandId);
		LOG.info("Purged the normberäkning draft of errand {}: the decided calculation is Lifecare's", sanitizeForLogging(errandId));
	}

	// Through the outbox in this transaction, so a saved decision never leaves its process waiting.
	private void publishPaymentDecision(final String municipalityId, final String namespace, final String errandId, final String outcome) {
		if (outcomeCarriesAmount(outcome)) {
			processEventPublisher.publishDecision(municipalityId, namespace, errandId, DECISION_APPROVED);
		} else {
			processEventPublisher.publishDecision(municipalityId, namespace, errandId, DECISION_REJECTED);
		}
	}
}
