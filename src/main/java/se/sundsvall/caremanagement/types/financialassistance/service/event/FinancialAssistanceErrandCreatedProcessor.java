package se.sundsvall.caremanagement.types.financialassistance.service.event;

import java.util.List;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.core.api.model.PatchErrand;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.core.service.event.ErrandCreated;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaChild;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaPerson;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;
import se.sundsvall.caremanagement.types.financialassistance.service.DefaultAssigneeService;
import se.sundsvall.caremanagement.types.financialassistance.service.ProtectedIdentityGate;

import static java.util.Optional.ofNullable;
import static org.springframework.transaction.annotation.Propagation.REQUIRES_NEW;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_NEEDS_MANUAL_REVIEW;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

@Component
class FinancialAssistanceErrandCreatedProcessor {

	private static final Logger LOG = LoggerFactory.getLogger(FinancialAssistanceErrandCreatedProcessor.class);

	enum Outcome {
		NOT_FINANCIAL_ASSISTANCE,
		FROZEN,
		PROCEED
	}

	private final FinancialAssistanceRepository financialAssistanceRepository;
	private final ErrandService errandService;
	private final DefaultAssigneeService defaultAssigneeService;
	private final ProtectedIdentityGate protectedIdentityGate;
	private final FinancialAssistanceProcessStarter processStarter;

	FinancialAssistanceErrandCreatedProcessor(final FinancialAssistanceRepository financialAssistanceRepository, final ErrandService errandService,
		final DefaultAssigneeService defaultAssigneeService, final ProtectedIdentityGate protectedIdentityGate,
		final FinancialAssistanceProcessStarter processStarter) {
		this.financialAssistanceRepository = financialAssistanceRepository;
		this.errandService = errandService;
		this.defaultAssigneeService = defaultAssigneeService;
		this.protectedIdentityGate = protectedIdentityGate;
		this.processStarter = processStarter;
	}

	@Transactional(propagation = REQUIRES_NEW)
	// Its own transaction, so the listener can retry it after a row conflict with the applicant-name sync.
	Outcome assignAndClassify(final ErrandCreated event) {
		return financialAssistanceRepository.findByErrandId(event.errandId())
			.map(entity -> {
				assignDefaultHandlaggare(event);

				if (protectedIdentityGate.protectedOrUnknown(event.municipalityId(), event.errandId(), identityParties(entity))) {
					// Deliberately neutral: the line must not tell a protected party from a failed check.
					LOG.info("Financial assistance errand {} held for manual review before automatic preparation", sanitizeForLogging(event.errandId()));
					// The reason is not recorded, so the protected status cannot be read from any errand field.
					freezeForManualReview(event);
					return Outcome.FROZEN;
				}

				return Outcome.PROCEED;
			})
			.orElse(Outcome.NOT_FINANCIAL_ASSISTANCE);
	}

	@Transactional(propagation = REQUIRES_NEW)
	// Apart from assignAndClassify, so a retry of the racy writes can never write a second start.
	void startProcess(final ErrandCreated event) {
		financialAssistanceRepository.findByErrandId(event.errandId())
			.ifPresent(entity -> processStarter.startFor(event.typeSlug(), event.municipalityId(), event.namespace(), event.errandId(), entity));
	}

	private void assignDefaultHandlaggare(final ErrandCreated event) {
		if (StringUtils.hasText(event.assignedUserId())) {
			return;
		}
		defaultAssigneeService.resolve(event.municipalityId())
			.ifPresent(assignedUserId -> errandService.updateErrand(event.municipalityId(), event.namespace(), event.errandId(),
				PatchErrand.create().withAssignedUserId(assignedUserId)));
	}

	private void freezeForManualReview(final ErrandCreated event) {
		errandService.updateErrand(event.municipalityId(), event.namespace(), event.errandId(),
			PatchErrand.create().withStatus(STATUS_NEEDS_MANUAL_REVIEW));
	}

	private static List<String> identityParties(final FinancialAssistanceEntity entity) {
		return Stream.concat(
			ofNullable(entity.getPersons()).orElseGet(List::of).stream().map(FaPerson::getPartyId),
			ofNullable(entity.getChildren()).orElseGet(List::of).stream().map(FaChild::getPartyId))
			.filter(StringUtils::hasText)
			.distinct()
			.toList();
	}
}
