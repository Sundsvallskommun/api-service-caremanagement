package se.sundsvall.caremanagement.types.financialassistance.service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.operaton.service.ProcessService;

import static java.util.Optional.ofNullable;

@Service
public class PeriodRulesService {

	static final String DECISION_KEY_DAY_CHECK = "Decision_dagersattningDagkontroll";

	private static final String OUTPUT_VARNING = "varning";
	private static final String OUTPUT_REGEL = "regel";

	private static final Logger LOG = LoggerFactory.getLogger(PeriodRulesService.class);

	private final ProcessService processService;

	PeriodRulesService(final ProcessService processService) {
		this.processService = processService;
	}

	public record PeriodVerdict(boolean warning, String rule) {

		public static PeriodVerdict none() {
			return new PeriodVerdict(false, null);
		}
	}

	// The boxed fields are nullable on purpose: to the table, null means not read.
	public record DayCheck(Boolean economicDecision, Boolean allDaysConsumed, boolean paymentFound, Boolean periodReadable,
		BigDecimal days, Integer nonRedDays, Integer nonRedDaysAlternative) {}

	public PeriodVerdict dayCheck(final String municipalityId, final DayCheck check) {
		final var variables = new HashMap<String, Object>();
		variables.put("afEkonomisktBeslut", check.economicDecision());
		variables.put("allaDagarForbrukade", check.allDaysConsumed());
		variables.put("utbetalningFinns", check.paymentFound());
		variables.put("periodLasbar", check.periodReadable());
		variables.put("uttagnaDagar", check.days());
		variables.put("ickeRodaDagar", check.nonRedDays());
		variables.put("ickeRodaDagarAlternativ", check.nonRedDaysAlternative());
		return evaluate(municipalityId, DECISION_KEY_DAY_CHECK, variables);
	}

	private PeriodVerdict evaluate(final String municipalityId, final String decisionKey, final Map<String, Object> variables) {
		try {
			final var rows = processService.evaluateDecision(municipalityId, decisionKey, variables);
			return firstRow(rows).map(PeriodRulesService::toVerdict).orElseGet(PeriodVerdict::none);
		} catch (final RuntimeException e) {
			LOG.warn("Period rules ({}) unavailable — skipping the period warning", decisionKey, e);
			return PeriodVerdict.none();
		}
	}

	private static Optional<Map<String, Object>> firstRow(final List<Map<String, Object>> rows) {
		return ofNullable(rows).orElseGet(List::of).stream().findFirst();
	}

	private static PeriodVerdict toVerdict(final Map<String, Object> row) {
		return new PeriodVerdict(Boolean.TRUE.equals(row.get(OUTPUT_VARNING)),
			ofNullable(row.get(OUTPUT_REGEL)).map(Object::toString).orElse(null));
	}
}
