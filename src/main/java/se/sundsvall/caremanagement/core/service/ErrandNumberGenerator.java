package se.sundsvall.caremanagement.core.service;

import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.core.integration.db.ErrandNumberSequenceRepository;
import se.sundsvall.caremanagement.core.integration.db.model.ErrandNumberSequenceEntity;

import static java.util.Locale.ROOT;
import static java.util.Optional.ofNullable;
import static java.util.function.Predicate.not;

@Component
class ErrandNumberGenerator {

	private static final String FALLBACK_PREFIX = "ERRAND";

	// The container runs in UTC; the errand number takes the Swedish calendar month.
	private static final ZoneId ERRAND_NUMBER_ZONE = ZoneId.of("Europe/Stockholm");

	private final ErrandNumberPrefixResolver prefixResolver;
	private final ErrandNumberSequenceRepository sequenceRepository;

	ErrandNumberGenerator(final ErrandNumberPrefixResolver prefixResolver, final ErrandNumberSequenceRepository sequenceRepository) {
		this.prefixResolver = prefixResolver;
		this.sequenceRepository = sequenceRepository;
	}

	String generate(final String municipalityId, final String namespace) {
		final var today = LocalDate.now(ERRAND_NUMBER_ZONE);
		final var year = today.getYear();
		final var month = today.getMonthValue();
		final var prefix = prefixResolver.resolvePrefix(municipalityId, namespace)
			.filter(StringUtils::hasText)
			.orElseGet(() -> fallbackPrefix(namespace));

		return "%s-%02d%02d%04d".formatted(prefix, year % 100, month, nextSequenceValue(municipalityId, namespace, year, month));
	}

	private long nextSequenceValue(final String municipalityId, final String namespace, final int year, final int month) {
		// Seed the row first, so the locked read below always has a row to lock.
		sequenceRepository.ensureSequenceRow(municipalityId, namespace, year, month);

		final var sequence = sequenceRepository.findByMunicipalityIdAndNamespaceAndSequenceYearAndSequenceMonth(municipalityId, namespace, year, month)
			.orElseGet(() -> ErrandNumberSequenceEntity.create()
				.withMunicipalityId(municipalityId)
				.withNamespace(namespace)
				.withSequenceYear(year)
				.withSequenceMonth(month)
				.withCurrentValue(0L));

		final var next = sequence.getCurrentValue() + 1;
		sequenceRepository.save(sequence.withCurrentValue(next));
		return next;
	}

	private static String fallbackPrefix(final String namespace) {
		return ofNullable(namespace)
			.filter(not(String::isBlank))
			.map(value -> value.toUpperCase(ROOT))
			.orElse(FALLBACK_PREFIX);
	}
}
