package se.sundsvall.caremanagement.core.service.registry;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class ErrandTypeRegistry {

	private final Map<String, ErrandTypeContribution> bySlug;

	ErrandTypeRegistry(final List<ErrandTypeContribution> contributions) {
		this.bySlug = contributions.stream()
			.collect(Collectors.toUnmodifiableMap(
				ErrandTypeContribution::typeSlug,
				c -> c));
	}

	public Set<String> knownSlugs() {
		return bySlug.keySet();
	}

	public ErrandTypeContribution get(final String typeSlug) {
		return Optional.ofNullable(bySlug.get(typeSlug))
			.orElseThrow(() -> new IllegalArgumentException("Unknown errand type: " + typeSlug));
	}

	public boolean exists(final String typeSlug) {
		return bySlug.containsKey(typeSlug);
	}

	public boolean isValidStatus(final String typeSlug, final String status) {
		return Optional.ofNullable(bySlug.get(typeSlug))
			.map(c -> c.isValidStatus(status))
			.orElse(false);
	}

	public boolean isValidTransition(final String typeSlug, final String fromStatus, final String toStatus) {
		return Optional.ofNullable(bySlug.get(typeSlug))
			.map(c -> c.isValidTransition(fromStatus, toStatus))
			.orElse(false);
	}

	public boolean hasTransitionTable(final String typeSlug) {
		return Optional.ofNullable(bySlug.get(typeSlug))
			.map(ErrandTypeContribution::hasTransitionTable)
			.orElse(false);
	}

	public boolean requiresTypedCreate(final String typeSlug) {
		return Optional.ofNullable(bySlug.get(typeSlug))
			.map(ErrandTypeContribution::typedCreateOnly)
			.orElse(false);
	}
}
