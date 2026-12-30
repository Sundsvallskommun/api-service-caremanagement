package se.sundsvall.caremanagement.notifications.service;

import jakarta.persistence.criteria.AbstractQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Subquery;
import java.util.ArrayList;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.cocaseworkers.integration.db.model.CoCaseworkerEntity;
import se.sundsvall.caremanagement.core.integration.db.model.ErrandEntity;
import se.sundsvall.caremanagement.core.service.ErrandNotificationFilter;
import se.sundsvall.caremanagement.notifications.integration.db.model.NotificationEntity;

import static org.springframework.util.StringUtils.hasText;

@Component
class NotificationErrandFilter implements ErrandNotificationFilter {

	private static final String ACKNOWLEDGED = "acknowledged";
	private static final String HANDLED = "handled";
	private static final String FIELD_ERRAND_ID = "errandId";

	@Override
	public Specification<ErrandEntity> hasUnacknowledgedNotifications(final String municipalityId, final String namespace, final String ownerId) {
		return hasNotificationsWithFalseFlag(ACKNOWLEDGED, municipalityId, namespace, ownerId);
	}

	@Override
	public Specification<ErrandEntity> hasUnhandledNotifications(final String municipalityId, final String namespace, final String ownerId) {
		return hasNotificationsWithFalseFlag(HANDLED, municipalityId, namespace, ownerId);
	}

	private static Specification<ErrandEntity> hasNotificationsWithFalseFlag(final String flag, final String municipalityId,
		final String namespace, final String ownerId) {

		return (root, query, cb) -> {
			final var subquery = query.subquery(String.class);
			final var notification = subquery.from(NotificationEntity.class);

			final var predicates = new ArrayList<Predicate>();
			predicates.add(cb.equal(notification.get(FIELD_ERRAND_ID), root.get("id")));
			predicates.add(cb.equal(notification.get("municipalityId"), municipalityId));
			predicates.add(cb.equal(notification.get("namespace"), namespace));
			predicates.add(cb.isFalse(notification.get(flag)));
			if (hasText(ownerId)) {
				predicates.add(cb.or(
					cb.equal(notification.get("ownerId"), ownerId),
					cb.exists(coCaseworkerExists(subquery, cb, notification, municipalityId, namespace, ownerId))));
			}

			subquery.select(notification.get("id")).where(predicates.toArray(Predicate[]::new));
			return cb.exists(subquery);
		};
	}

	/** Nested under the notification subquery so it can correlate on notification.errandId. */
	private static Subquery<String> coCaseworkerExists(final AbstractQuery<?> enclosing, final CriteriaBuilder cb,
		final Path<?> notification, final String municipalityId, final String namespace, final String ownerId) {

		final var subquery = enclosing.subquery(String.class);
		final var coCaseworker = subquery.from(CoCaseworkerEntity.class);

		final var predicates = new ArrayList<Predicate>();
		predicates.add(cb.equal(coCaseworker.get(FIELD_ERRAND_ID), notification.get(FIELD_ERRAND_ID)));
		predicates.add(cb.equal(coCaseworker.get("municipalityId"), municipalityId));
		predicates.add(cb.equal(coCaseworker.get("namespace"), namespace));
		predicates.add(cb.equal(coCaseworker.get("userId"), ownerId));

		subquery.select(coCaseworker.get("id")).where(predicates.toArray(Predicate[]::new));
		return subquery;
	}
}
