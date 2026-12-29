package se.sundsvall.caremanagement.types.financialassistance.service.mapper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static java.util.Optional.ofNullable;

// Data minimisation: a field not on an allowed path is dropped, so a new SSBTEK field stays out until it is listed.
// Keys match exactly (the answers are converted from XML); a list is not a path step; an object or list where a path
// ends is dropped whole.
public final class SsbtekFieldAllowlist {

	private static final String PATH_SEPARATOR = "\\.";
	private static final Object DROPPED = new Object();

	private final Node root;

	private SsbtekFieldAllowlist(final Node root) {
		this.root = root;
	}

	public static SsbtekFieldAllowlist of(final Collection<String> paths) {
		final var root = new Node();
		paths.forEach(path -> root.add(0, split(path)));
		return new SsbtekFieldAllowlist(root);
	}

	private static String[] split(final String path) {
		final var steps = ofNullable(path).orElse("").split(PATH_SEPARATOR, -1);
		if (steps.length < 2) {
			throw new IllegalArgumentException("An allowed path is an agency and at least one field, not '%s'".formatted(path));
		}
		for (final var step : steps) {
			if (step.isBlank()) {
				throw new IllegalArgumentException("An allowed path has no empty steps, not '%s'".formatted(path));
			}
		}
		return steps;
	}

	public Map<String, Map<String, Object>> retainIn(final Map<String, Map<String, Object>> agencies) {
		final var retained = new LinkedHashMap<String, Map<String, Object>>();
		ofNullable(agencies).orElseGet(Map::of).forEach((agency, answer) -> {
			final var node = root.children.get(agency);
			if (node != null && answer != null) {
				retained.put(agency, retainFields(answer, node));
			}
		});
		return retained;
	}

	private static Map<String, Object> retainFields(final Map<?, ?> fields, final Node node) {
		final var retained = new LinkedHashMap<String, Object>();
		fields.forEach((key, value) -> {
			final var name = String.valueOf(key);
			final var child = node.children.get(name);
			if (child != null) {
				final var kept = retain(value, child);
				if (kept != DROPPED) {
					retained.put(name, kept);
				}
			}
		});
		return retained;
	}

	private static Object retain(final Object value, final Node node) {
		if (value instanceof final Map<?, ?> fields) {
			return retainObject(fields, node);
		}
		if (value instanceof final Collection<?> items) {
			return retainItems(items, node);
		}
		return retainPlainValue(value, node);
	}

	private static Object retainObject(final Map<?, ?> fields, final Node node) {
		if (node.children.isEmpty()) {
			return DROPPED;
		}
		return retainFields(fields, node);
	}

	private static Object retainPlainValue(final Object value, final Node node) {
		if (value == null || (node.leaf && isPlainValue(value))) {
			return value;
		}
		return DROPPED;
	}

	private static List<Object> retainItems(final Collection<?> items, final Node node) {
		final var retained = new ArrayList<Object>();
		for (final var item : items) {
			final var kept = retain(item, node);
			if (kept != DROPPED) {
				retained.add(kept);
			}
		}
		return retained;
	}

	private static boolean isPlainValue(final Object value) {
		return value instanceof CharSequence || value instanceof Number || value instanceof Boolean;
	}

	private static final class Node {

		private boolean leaf;
		private final Map<String, Node> children = new LinkedHashMap<>();

		private void add(final int index, final String[] steps) {
			if (index == steps.length) {
				leaf = true;
				return;
			}
			children.computeIfAbsent(steps[index], step -> new Node()).add(index + 1, steps);
		}
	}
}
