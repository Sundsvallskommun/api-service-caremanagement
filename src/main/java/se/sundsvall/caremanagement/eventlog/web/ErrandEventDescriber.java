package se.sundsvall.caremanagement.eventlog.web;

import java.util.List;
import java.util.Map;
import java.util.Optional;

final class ErrandEventDescriber {

	private static final Map<String, String[]> NOUNS = Map.ofEntries(
		Map.entry("decisions", new String[] {
			"beslut", "beslut"
		}),
		Map.entry("notes", new String[] {
			"anteckning", "anteckningar"
		}),
		Map.entry("attachments", new String[] {
			"bilaga", "bilagor"
		}),
		Map.entry("stakeholders", new String[] {
			"intressent", "intressenter"
		}),
		Map.entry("documents", new String[] {
			"dokument", "dokument"
		}),
		Map.entry("messages", new String[] {
			"meddelande", "meddelanden"
		}),
		Map.entry("parameters", new String[] {
			"parameter", "parametrar"
		}),
		Map.entry("permits", new String[] {
			"tillstånd", "tillstånd"
		}),
		Map.entry("referrals", new String[] {
			"remiss", "remisser"
		}),
		Map.entry("notifications", new String[] {
			"notis", "notiser"
		}),
		Map.entry("incomes", new String[] {
			"inkomst", "inkomster"
		}),
		Map.entry("expenses", new String[] {
			"utgift", "utgifter"
		}),
		Map.entry("persons", new String[] {
			"person", "personer"
		}),
		Map.entry("warnings", new String[] {
			"varning", "varningar"
		}),
		Map.entry("status-history", new String[] {
			"statushistorik", "statushistorik"
		}),
		Map.entry("data", new String[] {
			"ärendeuppgifter", "ärendeuppgifter"
		}),
		Map.entry("header", new String[] {
			"beräkningshuvud", "beräkningshuvud"
		}),
		Map.entry("draft", new String[] {
			"utkastberäkning", "utkastberäkning"
		}),
		Map.entry("ssbtek", new String[] {
			"SSBTEK-underlag", "SSBTEK-underlag"
		}),
		Map.entry("household-identifiers", new String[] {
			"hushållets personnummer", "hushållets personnummer"
		}),
		Map.entry("processes", new String[] {
			"process", "processer"
		}),
		Map.entry("process-activities", new String[] {
			"processaktivitet", "processaktiviteter"
		}));

	private ErrandEventDescriber() {}

	static String describe(final String method, final List<String> tail, final boolean itemLevel) {
		if (tail.isEmpty()) {
			return switch (method) {
				case "GET" -> "Öppnade ärendet";
				case "POST" -> "Skapade ärendet";
				case "PUT", "PATCH" -> "Uppdaterade ärendet";
				case "DELETE" -> "Tog bort ärendet";
				default -> "Ärende";
			};
		}

		final var leaf = tail.get(tail.size() - 1);

		if ("restore".equals(leaf)) {
			final String resource;
			if (tail.size() >= 2) {
				resource = tail.get(tail.size() - 2);
			} else {
				resource = "rad";
			}
			return "Återställde " + singular(resource) + calculationContext(tail, resource);
		}
		if ("acknowledged".equals(leaf)) {
			return "Kvitterade notiser";
		}

		final String noun;
		if ("GET".equals(method) && !itemLevel) {
			noun = plural(leaf);
		} else {
			noun = singular(leaf);
		}
		return verb(method) + " " + noun + calculationContext(tail, leaf);
	}

	private static String verb(final String method) {
		return switch (method) {
			case "GET" -> "Visade";
			case "POST" -> "Lade till";
			case "PUT", "PATCH" -> "Uppdaterade";
			case "DELETE" -> "Tog bort";
			default -> method;
		};
	}

	private static String calculationContext(final List<String> tail, final String resource) {
		final var rowType = "incomes".equals(resource) || "expenses".equals(resource) || "persons".equals(resource);
		if (tail.contains("calculation") && rowType) {
			return " i utkastberäkningen";
		}
		return "";
	}

	private static String singular(final String leaf) {
		final var mapped = NOUNS.get(leaf);
		if (mapped != null) {
			return mapped[0];
		}
		final var humanized = humanize(leaf);
		if (humanized.endsWith("s")) {
			return humanized.substring(0, humanized.length() - 1);
		}
		return humanized;
	}

	private static String plural(final String leaf) {
		return Optional.ofNullable(NOUNS.get(leaf)).map(mapped -> mapped[1]).orElseGet(() -> humanize(leaf));
	}

	private static String humanize(final String leaf) {
		return leaf.replace('-', ' ');
	}
}
