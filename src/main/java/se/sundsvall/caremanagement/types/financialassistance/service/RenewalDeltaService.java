package se.sundsvall.caremanagement.types.financialassistance.service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.operaton.service.ProcessService;

@Service
public class RenewalDeltaService {

	static final String DECISION_KEY = "Decision_ateransokanDelta";
	private static final String OUTPUT_VARNING = "varning";
	private static final String OUTPUT_REGEL = "regel";

	private static final Logger LOG = LoggerFactory.getLogger(RenewalDeltaService.class);

	private final ProcessService processService;

	RenewalDeltaService(final ProcessService processService) {
		this.processService = processService;
	}

	public record DeltaVerdict(boolean warning, String rule) {}

	public DeltaVerdict classify(final String municipalityId, final String changeKind, final int changeCount, final BigDecimal changePercent) {
		try {
			final var variables = new HashMap<String, Object>();
			variables.put("changeKind", orEmpty(changeKind));
			variables.put("changeCount", changeCount);
			variables.put("changePercent", Optional.ofNullable(changePercent).orElse(BigDecimal.ZERO));

			final var rows = processService.evaluateDecision(municipalityId, DECISION_KEY, variables);
			if (rows.isEmpty()) {
				return new DeltaVerdict(false, null);
			}
			final var row = rows.getFirst();
			return new DeltaVerdict(Boolean.TRUE.equals(row.get(OUTPUT_VARNING)), str(row.get(OUTPUT_REGEL)));
		} catch (final RuntimeException e) {
			LOG.warn("Renewal delta rules ({}) unavailable — skipping the delta flag", DECISION_KEY, e);
			return new DeltaVerdict(false, null);
		}
	}

	private static String str(final Object value) {
		return Optional.ofNullable(value).map(Object::toString).orElse(null);
	}

	private static String orEmpty(final String value) {
		return Optional.ofNullable(value).orElse("");
	}
}
