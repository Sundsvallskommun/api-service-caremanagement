package se.sundsvall.caremanagement.core.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.core.api.model.Errand;
import se.sundsvall.caremanagement.core.api.model.FindErrandsResponse;
import se.sundsvall.caremanagement.core.api.model.PatchErrand;
import se.sundsvall.caremanagement.core.integration.db.ErrandRepository;
import se.sundsvall.caremanagement.core.integration.db.model.ErrandEntity;
import se.sundsvall.caremanagement.core.service.event.ErrandAssigned;
import se.sundsvall.caremanagement.core.service.event.ErrandCreated;
import se.sundsvall.caremanagement.core.service.event.ErrandDeleted;
import se.sundsvall.caremanagement.core.service.event.ErrandStatusChanged;
import se.sundsvall.caremanagement.core.service.registry.ErrandTypeRegistry;
import se.sundsvall.caremanagement.shared.ErrandAccessGuard;
import se.sundsvall.caremanagement.shared.NotificationRequest;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.support.Identifier;

import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.temporal.ChronoUnit.MILLIS;
import static java.util.Optional.ofNullable;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.util.StringUtils.hasText;
import static se.sundsvall.caremanagement.core.integration.db.specification.ErrandSpecification.withNamespaceAndMunicipalityId;
import static se.sundsvall.caremanagement.core.service.mapper.ErrandMapper.toErrand;
import static se.sundsvall.caremanagement.core.service.mapper.ErrandMapper.toErrandEntity;
import static se.sundsvall.caremanagement.core.service.mapper.ErrandMapper.toErrandList;
import static se.sundsvall.caremanagement.core.service.mapper.ErrandMapper.toFindErrandsResponse;
import static se.sundsvall.caremanagement.core.service.mapper.PatchMapper.patchErrand;

@Service
@Transactional
public class ErrandService implements ErrandAccessGuard {

	private static final String NOT_FOUND_MESSAGE = "No errand with id '%s' found in namespace '%s' for municipality id '%s'";
	private static final String TYPED_CREATE_ONLY_MESSAGE = "Errands of type '%s' must be created via the type's own endpoint (which seeds the type data and starts its process), not the generic POST /errands";
	private static final String TRANSITION_NOT_ALLOWED_MESSAGE = "An errand of type '%s' cannot go from status '%s' to '%s'";

	private final ErrandRepository errandRepository;
	private final ErrandNumberGenerator errandNumberGenerator;
	private final ApplicationEventPublisher publisher;
	private final ErrandNotificationFilter errandNotificationFilter;
	private final ErrandTypeRegistry errandTypeRegistry;

	ErrandService(final ErrandRepository errandRepository, final ErrandNumberGenerator errandNumberGenerator, final ApplicationEventPublisher publisher,
		final ErrandNotificationFilter errandNotificationFilter, final ErrandTypeRegistry errandTypeRegistry) {
		this.errandRepository = errandRepository;
		this.errandNumberGenerator = errandNumberGenerator;
		this.publisher = publisher;
		this.errandNotificationFilter = errandNotificationFilter;
		this.errandTypeRegistry = errandTypeRegistry;
	}

	public String createErrand(final String municipalityId, final String namespace, final Errand errand) {
		if (hasText(errand.getTypeSlug()) && errandTypeRegistry.requiresTypedCreate(errand.getTypeSlug())) {
			throw Problem.valueOf(BAD_REQUEST, TYPED_CREATE_ONLY_MESSAGE.formatted(errand.getTypeSlug()));
		}
		return create(municipalityId, namespace, errand);
	}

	public String createTypedErrand(final String municipalityId, final String namespace, final Errand errand) {
		return create(municipalityId, namespace, errand);
	}

	private String create(final String municipalityId, final String namespace, final Errand errand) {
		final var entity = toErrandEntity(errand, namespace, municipalityId);
		if (!hasText(entity.getErrandNumber())) {
			entity.setErrandNumber(errandNumberGenerator.generate(municipalityId, namespace));
		}

		final var saved = errandRepository.save(entity);
		final var timestamp = nowTs();

		publisher.publishEvent(new ErrandCreated(
			saved.getId(), saved.getTypeSlug(), municipalityId, namespace,
			saved.getReporterUserId(), saved.getAssignedUserId(), timestamp));

		publishAssignmentNotification(municipalityId, namespace, saved.getId(), saved.getAssignedUserId(), saved.getReporterUserId(),
			"CREATE", "Nytt ärende har tilldelats dig");
		return saved.getId();
	}

	public Errand readErrand(final String municipalityId, final String namespace, final String errandId) {
		return toErrand(findEntity(municipalityId, namespace, errandId));
	}

	@Override
	@Transactional(readOnly = true)
	public void verifyExistingErrand(final String municipalityId, final String namespace, final String errandId) {
		if (!errandRepository.existsByIdAndNamespaceAndMunicipalityId(errandId, namespace, municipalityId)) {
			throw Problem.valueOf(NOT_FOUND, NOT_FOUND_MESSAGE.formatted(errandId, namespace, municipalityId));
		}
	}

	@Transactional(readOnly = true)
	public FindErrandsResponse findErrands(final String municipalityId, final String namespace, final Specification<ErrandEntity> filter,
		final boolean hasUnacknowledgedNotifications, final boolean hasUnhandledNotifications, final String notificationOwnerId, final Pageable pageable) {

		var combined = withNamespaceAndMunicipalityId(namespace, municipalityId);
		combined = ofNullable(filter).map(combined::and).orElse(combined);
		if (hasUnacknowledgedNotifications) {
			combined = combined.and(errandNotificationFilter.hasUnacknowledgedNotifications(municipalityId, namespace, notificationOwnerId));
		}
		if (hasUnhandledNotifications) {
			combined = combined.and(errandNotificationFilter.hasUnhandledNotifications(municipalityId, namespace, notificationOwnerId));
		}
		return toFindErrandsResponse(errandRepository.findAll(combined, pageable));
	}

	@Transactional(readOnly = true)
	public long countErrands(final String municipalityId, final String namespace, final Specification<ErrandEntity> filter) {
		final var baseFilter = withNamespaceAndMunicipalityId(namespace, municipalityId);
		final var fullFilter = ofNullable(filter).map(baseFilter::and).orElse(baseFilter);
		return errandRepository.count(fullFilter);
	}

	@Transactional(readOnly = true)
	public List<Errand> findByStatusTouchedBefore(final String municipalityId, final String namespace, final String status, final OffsetDateTime cutoff) {
		return toErrandList(errandRepository.findByMunicipalityIdAndNamespaceAndStatusAndTouchedLessThanEqual(municipalityId, namespace, status, cutoff));
	}

	public void updateErrand(final String municipalityId, final String namespace, final String errandId, final PatchErrand patch) {
		final var entity = findEntity(municipalityId, namespace, errandId);
		final var previousAssignee = entity.getAssignedUserId();
		final var previousStatus = entity.getStatus();

		verifyStatusTransition(entity, patch.getStatus());
		patchErrand(entity, patch);
		errandRepository.save(entity);

		final var newAssignee = entity.getAssignedUserId();
		final var newStatus = entity.getStatus();
		final var timestamp = nowTs();
		// Read on the request thread: the async listeners run where the Identifier is no longer bound.
		final var changedBy = Optional.ofNullable(Identifier.get()).map(Identifier::getValue).orElse(null);

		ofNullable(newStatus)
			.filter(s -> !s.equals(previousStatus))
			.ifPresent(s -> publisher.publishEvent(new ErrandStatusChanged(
				entity.getId(), entity.getTypeSlug(), municipalityId, namespace,
				previousStatus, s, changedBy, timestamp)));

		if (hasText(newAssignee) && !newAssignee.equals(previousAssignee)) {
			publisher.publishEvent(new ErrandAssigned(
				entity.getId(), entity.getTypeSlug(), municipalityId, namespace,
				previousAssignee, newAssignee, changedBy, timestamp));

			publishAssignmentNotification(municipalityId, namespace, entity.getId(), newAssignee, entity.getReporterUserId(),
				"UPDATE", "Ärendet har tilldelats dig");
		}
	}

	public void linkProcessInstanceIfUnlinked(final String municipalityId, final String namespace, final String errandId, final String processInstanceId) {
		errandRepository.updateProcessInstanceIdWhereUnset(municipalityId, namespace, errandId, processInstanceId);
	}

	public void updateApplicantName(final String errandId, final String applicantName) {
		errandRepository.updateApplicantName(errandId, applicantName);
	}

	public void deleteErrand(final String municipalityId, final String namespace, final String errandId) {
		final var entity = findEntity(municipalityId, namespace, errandId);
		final var typeSlug = entity.getTypeSlug();
		errandRepository.delete(entity);

		// Read on the request thread: the async listeners run where the Identifier is no longer bound.
		final var deletedBy = Optional.ofNullable(Identifier.get()).map(Identifier::getValue).orElse(null);
		publisher.publishEvent(new ErrandDeleted(errandId, typeSlug, municipalityId, namespace, deletedBy, nowTs()));
	}

	private ErrandEntity findEntity(final String municipalityId, final String namespace, final String errandId) {
		return errandRepository.findByIdAndNamespaceAndMunicipalityId(errandId, namespace, municipalityId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, NOT_FOUND_MESSAGE.formatted(errandId, namespace, municipalityId)));
	}

	private void verifyStatusTransition(final ErrandEntity entity, final String toStatus) {
		if (toStatus == null || toStatus.equals(entity.getStatus()) || !hasText(entity.getTypeSlug()) || !errandTypeRegistry.hasTransitionTable(entity.getTypeSlug())) {
			return;
		}
		if (!errandTypeRegistry.isValidTransition(entity.getTypeSlug(), entity.getStatus(), toStatus)) {
			throw Problem.valueOf(CONFLICT, TRANSITION_NOT_ALLOWED_MESSAGE.formatted(entity.getTypeSlug(), entity.getStatus(), toStatus));
		}
	}

	private void publishAssignmentNotification(final String municipalityId, final String namespace, final String errandId,
		final String assignedUserId, final String reporterUserId, final String type, final String description) {

		if (!hasText(assignedUserId) || assignedUserId.equals(reporterUserId)) {
			return;
		}
		publisher.publishEvent(new NotificationRequest(
			municipalityId, namespace, errandId, assignedUserId, reporterUserId, type, "ERRAND", description));
	}

	private static OffsetDateTime nowTs() {
		return now(systemDefault()).truncatedTo(MILLIS);
	}
}
