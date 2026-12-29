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
public class ApplicationRulesService {

	static final String DECISION_KEY_QUESTIONS = "Decision_ansokanFragor";
	static final String DECISION_KEY_INCOME = "Decision_inkomstMotForegaende";
	static final String DECISION_KEY_CALCULATION = "Decision_ansokanMotBerakning";

	private static final String OUTPUT_VARNING = "varning";
	private static final String OUTPUT_VARNINGSKOD = "varningskod";
	private static final String OUTPUT_REGEL = "regel";

	// The tables write "-" in the code and text columns of their no-warning rows.
	private static final String NO_VALUE = "-";

	private static final Logger LOG = LoggerFactory.getLogger(ApplicationRulesService.class);

	private final ProcessService processService;

	ApplicationRulesService(final ProcessService processService) {
		this.processService = processService;
	}

	public record RuleVerdict(boolean warning, String code, String rule) {

		public static RuleVerdict none() {
			return new RuleVerdict(false, null, null);
		}
	}

	public RuleVerdict question(final String municipalityId, final String question, final String answer) {
		final var variables = new HashMap<String, Object>();
		variables.put("fraga", orEmpty(question));
		variables.put("svar", orEmpty(answer));
		return evaluate(municipalityId, DECISION_KEY_QUESTIONS, variables);
	}

	public RuleVerdict incomeAgainstPrevious(final String municipalityId, final String incomeType, final boolean onPrevious,
		final boolean inApplication, final BigDecimal previousAmount, final BigDecimal applicationSum) {

		final var variables = new HashMap<String, Object>();
		variables.put("inkomstslag", orEmpty(incomeType));
		variables.put("fannsForegaende", onPrevious);
		variables.put("finnsIAnsokan", inApplication);
		variables.put("summaForegaende", previousAmount);
		variables.put("summaAnsokan", applicationSum);
		return evaluate(municipalityId, DECISION_KEY_INCOME, variables);
	}

	public RuleVerdict againstPreviousCalculation(final String municipalityId, final String comparison, final boolean sameAsPrevious) {
		final var variables = new HashMap<String, Object>();
		variables.put("jamforelse", orEmpty(comparison));
		variables.put("sammaSomForegaende", sameAsPrevious);
		return evaluate(municipalityId, DECISION_KEY_CALCULATION, variables);
	}

	private RuleVerdict evaluate(final String municipalityId, final String decisionKey, final Map<String, Object> variables) {
		try {
			final var rows = processService.evaluateDecision(municipalityId, decisionKey, variables);
			return firstRow(rows).map(ApplicationRulesService::toVerdict).orElseGet(RuleVerdict::none);
		} catch (final RuntimeException e) {
			LOG.warn("Återansökan rules ({}) unavailable — skipping the rule warning", decisionKey, e);
			return RuleVerdict.none();
		}
	}

	private static Optional<Map<String, Object>> firstRow(final List<Map<String, Object>> rows) {
		return ofNullable(rows).orElseGet(List::of).stream().findFirst();
	}

	private static RuleVerdict toVerdict(final Map<String, Object> row) {
		return new RuleVerdict(Boolean.TRUE.equals(row.get(OUTPUT_VARNING)), value(row.get(OUTPUT_VARNINGSKOD)), value(row.get(OUTPUT_REGEL)));
	}

	private static String value(final Object output) {
		return ofNullable(output).map(Object::toString).filter(text -> !NO_VALUE.equals(text)).orElse(null);
	}

	private static String orEmpty(final String value) {
		return ofNullable(value).orElse("");
	}
}
