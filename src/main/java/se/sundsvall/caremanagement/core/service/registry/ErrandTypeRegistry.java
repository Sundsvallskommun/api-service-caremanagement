package se.sundsvall.caremanagement.core.service.registry;

import java.util.Set;

/**
 * Read-only view of registered errand types.
 *
 * Type modules don't talk to this — they contribute via {@link ErrandTypeContribution}
 * beans. Core and other modules use this to validate slugs, look up displayable names,
 * and verify status transitions.
 */
public interface ErrandTypeRegistry {

	Set<String> knownSlugs();

	ErrandTypeContribution get(String typeSlug);

	boolean exists(String typeSlug);

	boolean isValidStatus(String typeSlug, String status);

	boolean isValidTransition(String typeSlug, String fromStatus, String toStatus);

	/** Whether the type limits its status changes to a table. False for an unknown type. */
	boolean hasTransitionTable(String typeSlug);

	/** Whether this type may only be created via its module's dedicated endpoint, not the generic POST /errands. */
	boolean requiresTypedCreate(String typeSlug);
}
