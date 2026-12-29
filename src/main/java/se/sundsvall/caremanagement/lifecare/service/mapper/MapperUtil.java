package se.sundsvall.caremanagement.lifecare.service.mapper;

import generated.se.sundsvall.lifecareintegrator.CalculationProposal;
import generated.se.sundsvall.lifecareintegrator.Lookup;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.toMap;

public final class MapperUtil {

	// FamilyCare refuses the whole calculation (400) when a row's note is longer than this.
	public static final int LIFECARE_NOTE_MAX_LENGTH = 80;

	private MapperUtil() {}

	public static String toLifecareNote(final String note) {
		if ((note == null) || (note.length() <= LIFECARE_NOTE_MAX_LENGTH)) {
			return note;
		}
		return note.substring(0, LIFECARE_NOTE_MAX_LENGTH);
	}

	public static String normalize(final String value) {
		return ofNullable(value).map(v -> v.trim().toLowerCase()).orElse("");
	}

	public static OffsetDateTime toOffsetDateTime(final LocalDate date) {
		return ofNullable(date).map(value -> value.atStartOfDay().atOffset(ZoneOffset.UTC)).orElse(null);
	}

	public static String toText(final LocalDate date) {
		return ofNullable(date).map(LocalDate::toString).orElse(null);
	}

	public static Map<String, Integer> indexIncomeTypeIds(final CalculationProposal proposal) {
		return ofNullable(proposal)
			.map(CalculationProposal::getIncomeTypes)
			.orElseGet(List::of).stream()
			.filter(type -> (type.getName() != null) && (type.getId() != null))
			.collect(toMap(type -> normalize(type.getName()), Lookup::getId, (first, second) -> first, LinkedHashMap::new));
	}
}
