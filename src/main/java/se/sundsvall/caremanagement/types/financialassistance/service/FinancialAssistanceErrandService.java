package se.sundsvall.caremanagement.types.financialassistance.service;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import se.sundsvall.caremanagement.attachments.service.AttachmentService;
import se.sundsvall.caremanagement.core.api.model.Errand;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.decisions.api.model.Decision;
import se.sundsvall.caremanagement.decisions.service.DecisionService;
import se.sundsvall.caremanagement.formsnapshot.api.model.FormSnapshot;
import se.sundsvall.caremanagement.formsnapshot.service.FormSnapshotService;
import se.sundsvall.caremanagement.stakeholders.service.StakeholderService;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CreateFinancialAssistanceRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.FinancialAssistanceData;
import se.sundsvall.caremanagement.types.financialassistance.api.model.FinancialAssistanceView;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;
import se.sundsvall.dept44.problem.Problem;

import static java.util.Optional.ofNullable;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_RECEIVED;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.applicationTypeForSlug;
import static se.sundsvall.caremanagement.types.financialassistance.service.mapper.FinancialAssistanceMapper.toEntity;
import static se.sundsvall.caremanagement.types.financialassistance.service.mapper.FinancialAssistanceMapper.toStakeholders;
import static se.sundsvall.caremanagement.types.financialassistance.service.mapper.FinancialAssistanceMapper.toView;
import static se.sundsvall.caremanagement.types.financialassistance.service.mapper.FinancialAssistanceMapper.updateEntity;

@Service
@Transactional
public class FinancialAssistanceErrandService {

	private static final String DEFAULT_TITLE = "Financial assistance";

	private static final String RECOMMENDATION_TYPE = "RECOMMENDATION";
	static final String ERROR_NO_FINANCIAL_ASSISTANCE_DATA = "Errand %s has no financial assistance data to link a Lifecare reference to";
	static final String ERROR_CALCULATION_ALREADY_LINKED = "Errand %s already has another normberäkning linked; read the errand again instead of creating another calculation";
	static final String ERROR_DECISION_ALREADY_LINKED = "Beslut %s was created in Lifecare, but errand %s already has beslut %s linked; void beslut %s in Lifecare";

	private final ErrandService errandService;
	private final FinancialAssistanceRepository financialAssistanceRepository;
	private final StakeholderService stakeholderService;
	private final AttachmentService attachmentService;
	private final FormSnapshotService formSnapshotService;
	private final DecisionService decisionService;
	private final LifecareServiceIdService lifecareServiceIdService;

	FinancialAssistanceErrandService(final ErrandService errandService, final FinancialAssistanceRepository financialAssistanceRepository, final StakeholderService stakeholderService,
		final AttachmentService attachmentService, final FormSnapshotService formSnapshotService, final DecisionService decisionService,
		final LifecareServiceIdService lifecareServiceIdService) {
		this.errandService = errandService;
		this.financialAssistanceRepository = financialAssistanceRepository;
		this.stakeholderService = stakeholderService;
		this.attachmentService = attachmentService;
		this.formSnapshotService = formSnapshotService;
		this.decisionService = decisionService;
		this.lifecareServiceIdService = lifecareServiceIdService;
	}

	public String create(final String municipalityId, final String namespace, final String typeSlug, final CreateFinancialAssistanceRequest request,
		final List<MultipartFile> attachments, final MultipartFile caseData, final String formSnapshot) {
		final var envelope = Errand.create()
			.withTypeSlug(typeSlug)
			.withTitle(ofNullable(request.getTitle()).orElse(DEFAULT_TITLE))
			.withStatus(STATUS_RECEIVED)
			.withDescription(request.getDescription())
			.withPriority(request.getPriority())
			.withReporterUserId(request.getReporterUserId())
			.withAssignedUserId(request.getAssignedUserId());

		final var errandId = errandService.createTypedErrand(municipalityId, namespace, envelope);

		final var entity = ofNullable(toEntity(request.getData(), errandId))
			.orElseGet(() -> FinancialAssistanceEntity.create().withErrandId(errandId));
		entity.setApplicationType(applicationTypeForSlug(typeSlug));
		financialAssistanceRepository.save(entity);

		ofNullable(attachments)
			.filter(files -> !files.isEmpty())
			.ifPresent(files -> attachmentService.storeAndCombine(municipalityId, namespace, errandId, files));

		ofNullable(caseData)
			.ifPresent(file -> attachmentService.createCaseDataAttachment(municipalityId, namespace, errandId, file));

		ofNullable(formSnapshot)
			.filter(StringUtils::hasText)
			.ifPresent(payload -> formSnapshotService.saveErrandFormSnapshot(municipalityId, namespace, errandId, typeSlug, payload));

		// Last: creating a stakeholder publishes an event, so nothing after it should be able to roll the errand back.
		toStakeholders(ofNullable(request.getData()).map(FinancialAssistanceData::getPersons).orElse(null))
			.forEach(stakeholder -> stakeholderService.create(municipalityId, namespace, errandId, stakeholder));

		return errandId;
	}

	@Transactional(readOnly = true)
	public FormSnapshot readFormSnapshot(final String municipalityId, final String namespace, final String errandId) {
		errandService.readErrand(municipalityId, namespace, errandId);
		return formSnapshotService.readErrandFormSnapshot(errandId);
	}

	@Transactional(readOnly = true)
	public FinancialAssistanceView read(final String municipalityId, final String namespace, final String errandId) {
		final var envelope = errandService.readErrand(municipalityId, namespace, errandId);
		final var entity = financialAssistanceRepository.findByErrandId(errandId).orElse(null);
		return toView(envelope, entity)
			.withRecommendation(latestRecommendation(municipalityId, namespace, errandId))
			.withLifecareServiceId(lifecareServiceIdService.currentOrResolve(municipalityId, namespace, errandId));
	}

	private Decision latestRecommendation(final String municipalityId, final String namespace, final String errandId) {
		return decisionService.readAll(municipalityId, namespace, errandId).stream()
			.filter(decision -> RECOMMENDATION_TYPE.equals(decision.getDecisionType()))
			.findFirst()
			.orElse(null);
	}

	public void updateData(final String municipalityId, final String namespace, final String errandId, final FinancialAssistanceData data) {
		errandService.readErrand(municipalityId, namespace, errandId);
		final var entity = financialAssistanceRepository.findByErrandId(errandId)
			.orElseGet(() -> FinancialAssistanceEntity.create().withErrandId(errandId));
		financialAssistanceRepository.save(updateEntity(entity, data));
	}

	// Linked once, by a conditional update: the daily prepare and the caseworker's first save can both create one, and
	// the loser must not replace the winner's link.
	public void linkCalculation(final String municipalityId, final String namespace, final String errandId, final int calculationId) {
		final var linked = currentLink(municipalityId, namespace, errandId, FinancialAssistanceEntity::getLifecareCalculationId);
		if (linked.filter(id -> id == calculationId).isPresent()) {
			return;
		}
		if (linked.isEmpty() && (financialAssistanceRepository.linkLifecareCalculationIfAbsent(errandId, calculationId) == 1)) {
			return;
		}
		throw Problem.valueOf(CONFLICT, ERROR_CALCULATION_ALREADY_LINKED.formatted(errandId));
	}

	// The loser is told which decision it created, so the caseworker can void it in Lifecare.
	public void linkDecision(final String municipalityId, final String namespace, final String errandId, final int decisionId) {
		final var linked = currentLink(municipalityId, namespace, errandId, FinancialAssistanceEntity::getLifecareDecisionId);
		if (linked.filter(id -> id == decisionId).isPresent()) {
			return;
		}
		if (linked.isEmpty() && (financialAssistanceRepository.linkLifecareDecisionIfAbsent(errandId, decisionId) == 1)) {
			return;
		}
		final var winner = financialAssistanceRepository.findByErrandId(errandId).map(FinancialAssistanceEntity::getLifecareDecisionId).orElse(null);
		throw Problem.valueOf(CONFLICT, ERROR_DECISION_ALREADY_LINKED.formatted(decisionId, errandId, winner, decisionId));
	}

	private Optional<Integer> currentLink(final String municipalityId, final String namespace, final String errandId,
		final Function<FinancialAssistanceEntity, Integer> link) {
		errandService.readErrand(municipalityId, namespace, errandId);
		final var entity = financialAssistanceRepository.findByErrandId(errandId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, ERROR_NO_FINANCIAL_ASSISTANCE_DATA.formatted(errandId)));
		return Optional.ofNullable(link.apply(entity));
	}
}
