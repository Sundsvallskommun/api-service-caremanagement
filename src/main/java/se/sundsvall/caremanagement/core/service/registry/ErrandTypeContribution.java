package se.sundsvall.caremanagement.core.service.registry;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class ErrandTypeContribution {

	private final String typeSlug;
	private final String displayName;
	private final Map<String, String> statusDisplayNames;
	private final Set<String> allowedStatuses;
	private final Map<String, Set<String>> allowedTransitions;
	private final boolean typedCreateOnly;

	private ErrandTypeContribution(final Builder builder) {
		this.typeSlug = builder.typeSlug;
		this.displayName = builder.displayName;
		this.statusDisplayNames = Collections.unmodifiableMap(new LinkedHashMap<>(builder.statusDisplayNames));
		this.allowedStatuses = Set.copyOf(builder.statusDisplayNames.keySet());
		this.allowedTransitions = Map.copyOf(builder.allowedTransitions);
		this.typedCreateOnly = builder.typedCreateOnly;
	}

	public String typeSlug() {
		return typeSlug;
	}

	public String displayName() {
		return displayName;
	}

	public Map<String, String> statusDisplayNames() {
		return statusDisplayNames;
	}

	public Set<String> allowedStatuses() {
		return allowedStatuses;
	}

	public boolean typedCreateOnly() {
		return typedCreateOnly;
	}

	public boolean isValidStatus(final String status) {
		return allowedStatuses.contains(status);
	}

	public boolean hasTransitionTable() {
		return !allowedTransitions.isEmpty();
	}

	public boolean isValidTransition(final String fromStatus, final String toStatus) {
		return allowedTransitions
			.getOrDefault(fromStatus, Set.of())
			.contains(toStatus);
	}

	public static Builder builder(final String typeSlug) {
		return new Builder(typeSlug);
	}

	public static final class Builder {
		private final String typeSlug;
		private String displayName;
		private final Map<String, String> statusDisplayNames = new LinkedHashMap<>();
		private final Map<String, Set<String>> allowedTransitions = new HashMap<>();
		private boolean typedCreateOnly;

		private Builder(final String typeSlug) {
			this.typeSlug = typeSlug;
		}

		public Builder displayName(final String displayName) {
			this.displayName = displayName;
			return this;
		}

		public Builder typedCreateOnly(final boolean typedCreateOnly) {
			this.typedCreateOnly = typedCreateOnly;
			return this;
		}

		public Builder status(final String code, final String displayName) {
			statusDisplayNames.put(code, displayName);
			return this;
		}

		public Builder allowedStatuses(final String... statuses) {
			for (final String status : statuses) {
				statusDisplayNames.putIfAbsent(status, null);
			}
			return this;
		}

		public Builder allowedTransition(final String fromStatus, final String... toStatuses) {
			statusDisplayNames.putIfAbsent(fromStatus, null);
			for (final String toStatus : toStatuses) {
				statusDisplayNames.putIfAbsent(toStatus, null);
			}
			allowedTransitions
				.computeIfAbsent(fromStatus, _ -> new HashSet<>())
				.addAll(Set.of(toStatuses));
			return this;
		}

		public ErrandTypeContribution build() {
			return new ErrandTypeContribution(this);
		}
	}
}
