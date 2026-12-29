package se.sundsvall.caremanagement.eventlog.service;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.eventlog.api.model.ActorEventLog;
import se.sundsvall.caremanagement.eventlog.api.model.ErrandEventEntry;
import se.sundsvall.caremanagement.eventlog.integration.db.ErrandEventRepository;
import se.sundsvall.caremanagement.eventlog.integration.db.model.ErrandEventEntity;
import se.sundsvall.caremanagement.shared.ErrandAccessGuard;
import se.sundsvall.dept44.requestid.RequestId;
import se.sundsvall.dept44.support.Identifier;

import static java.time.OffsetDateTime.now;
import static org.springframework.transaction.annotation.Propagation.REQUIRES_NEW;

@Service
@Transactional
public class ErrandEventService {

	private static final Logger LOG = LoggerFactory.getLogger(ErrandEventService.class);

	// The total is returned with the capped page, so a truncated answer never passes for the whole.
	static final int ACTOR_EVENT_LIMIT = 1000;

	static final String SOURCE_FINANCIAL_AID = "FINANCIAL_AID";

	private static final String READ = "READ";

	private final ErrandEventRepository errandEventRepository;
	private final ErrandAccessGuard errandAccessGuard;

	ErrandEventService(final ErrandEventRepository errandEventRepository, final ErrandAccessGuard errandAccessGuard) {
		this.errandEventRepository = errandEventRepository;
		this.errandAccessGuard = errandAccessGuard;
	}

	public void recordEvent(final ErrandEventEntity entity) {
		errandEventRepository.save(entity.withCreated(now(ZoneId.systemDefault())));
	}

	public void recordEvents(final List<ErrandEventEntity> entities) {
		final var created = now(ZoneId.systemDefault());
		errandEventRepository.saveAll(entities.stream().map(entity -> entity.withCreated(created)).toList());
	}

	// Own transaction: the caller reads in a read-only transaction, which would not write the row.
	@Transactional(propagation = REQUIRES_NEW)
	public void recordFinancialAidRead(final String municipalityId, final String namespace, final String errandId, final Identifier caller,
		final String target, final String description) {
		errandAccessGuard.verifyExistingErrand(municipalityId, namespace, errandId);

		errandEventRepository.save(ErrandEventEntity.create()
			.withErrandId(errandId)
			.withMunicipalityId(municipalityId)
			.withNamespace(namespace)
			.withSource(SOURCE_FINANCIAL_AID)
			.withAction(READ)
			.withTarget(target)
			.withDescription(description)
			.withActor(caller.getValue())
			.withActorType(caller.getTypeString())
			.withRequestId(RequestId.get())
			.withCreated(now(ZoneId.systemDefault())));
	}

	public void recordDomainEvent(final ErrandEventEntity entity) {
		errandEventRepository.save(entity);
	}

	public void deleteForErrand(final String municipalityId, final String namespace, final String errandId) {
		final var deleted = errandEventRepository.deleteByErrandIdAndMunicipalityIdAndNamespace(errandId, municipalityId, namespace);
		LOG.info("Disposed {} event(s) for deleted errand {}", deleted, errandId);
	}

	@Transactional(readOnly = true)
	public List<ErrandEventEntry> listForErrand(final String municipalityId, final String namespace, final String errandId, final String action, final String actor, final String source, final boolean includeReads) {
		return errandEventRepository.findFiltered(municipalityId, namespace, errandId, action, actor, source, includeReads).stream()
			.map(ErrandEventService::toEvent)
			.toList();
	}

	@Transactional(readOnly = true)
	public ActorEventLog listForActor(final String municipalityId, final String namespace, final String actor, final String action, final String source,
		final OffsetDateTime from, final OffsetDateTime to) {
		final var events = errandEventRepository.findByActor(municipalityId, namespace, actor, action, source, from, to, PageRequest.of(0, ACTOR_EVENT_LIMIT)).stream()
			.map(ErrandEventService::toEvent)
			.toList();
		final var total = errandEventRepository.countByActor(municipalityId, namespace, actor, action, source, from, to);

		return new ActorEventLog(events, total);
	}

	@Transactional(readOnly = true)
	public long countForErrand(final String municipalityId, final String namespace, final String errandId, final String action, final String actor, final String source, final boolean includeReads) {
		return errandEventRepository.countFiltered(municipalityId, namespace, errandId, action, actor, source, includeReads);
	}

	private static ErrandEventEntry toEvent(final ErrandEventEntity e) {
		return new ErrandEventEntry(
			e.getId(),
			e.getErrandId(),
			e.getMunicipalityId(),
			e.getNamespace(),
			e.getSource(),
			e.getAction(),
			e.getTarget(),
			e.getDescription(),
			e.getHttpMethod(),
			e.getRequestPath(),
			e.getLifecareId(),
			e.getActor(),
			e.getActorType(),
			e.getRequestId(),
			e.getStatusCode(),
			e.getCreated());
	}
}
