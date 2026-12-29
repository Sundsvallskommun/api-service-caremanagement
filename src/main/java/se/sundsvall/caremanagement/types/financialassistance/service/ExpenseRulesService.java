package se.sundsvall.caremanagement.types.financialassistance.service;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.operaton.service.ProcessService;

import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.BUCKET_EXPENSE;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.BUCKET_SPECIAL_EXPENSE;

@Service
public class ExpenseRulesService {

	private static final String OUTPUT_APPROVED_AMOUNT = "approvedAmount";
	private static final String OUTPUT_BUCKET = "bucket";
	private static final String OUTPUT_VARNING = "varning";
	private static final String OUTPUT_REGEL = "regel";

	// The rule tree reads -1 as "no previous approved amount".
	private static final BigDecimal NO_HISTORY = BigDecimal.valueOf(-1);
	private static final String RULE_NO_MATCH = "Regelverket gav inget utslag för utgiften – manuell kontroll";
	private static final String RULE_UNAVAILABLE = "Regelverket kunde inte nås – utgiften är inte bedömd, manuell kontroll";

	// INTERNET is absent on purpose: the rules price no internet cost.
	private static final Map<String, String> DECISION_KEY_BY_COST_TYPE = Map.ofEntries(
		Map.entry("RENT", "Decision_hyra"),
		Map.entry("HOME_INSURANCE", "Decision_hemforsakring"),
		Map.entry("ELECTRICITY", "Decision_hushallsel"),
		Map.entry("UNEMPLOYMENT_FUND", "Decision_akasseavgift"),
		Map.entry("UNION_FEE", "Decision_fackavgift"),
		Map.entry("TRAVEL_APPROVED", "Decision_resor"),
		Map.entry("TRAVEL_MEDICAL_TRANSPORT", "Decision_sjukresor"),
		Map.entry("MEDICAL_CARE", "Decision_halsosjukvard"),
		Map.entry("MEDICINE", "Decision_medicin"),
		Map.entry("OTHER", "Decision_ovrigtBistand"));

	private static final Map<String, String> BUCKET_BY_COST_TYPE = Map.ofEntries(
		Map.entry("RENT", BUCKET_EXPENSE),
		Map.entry("ELECTRICITY", BUCKET_EXPENSE),
		Map.entry("HOME_INSURANCE", BUCKET_EXPENSE),
		Map.entry("UNEMPLOYMENT_FUND", BUCKET_EXPENSE),
		Map.entry("UNION_FEE", BUCKET_EXPENSE),
		Map.entry("TRAVEL_APPROVED", BUCKET_EXPENSE),
		Map.entry("TRAVEL_MEDICAL_TRANSPORT", BUCKET_SPECIAL_EXPENSE),
		Map.entry("MEDICAL_CARE", BUCKET_SPECIAL_EXPENSE),
		Map.entry("MEDICINE", BUCKET_SPECIAL_EXPENSE),
		Map.entry("OTHER", BUCKET_SPECIAL_EXPENSE));

	private static final Logger LOG = LoggerFactory.getLogger(ExpenseRulesService.class);

	private final ProcessService processService;

	ExpenseRulesService(final ProcessService processService) {
		this.processService = processService;
	}

	public record ExpenseVerdict(BigDecimal processAmount, String bucket, boolean warning, String rule) {}

	public static String bucketForCostType(final String costType) {
		return BUCKET_BY_COST_TYPE.getOrDefault(costType, BUCKET_EXPENSE);
	}

	public ExpenseVerdict verdict(final String municipalityId, final String costType, final BigDecimal appliedAmount,
		final BigDecimal previousApproved, final Integer applicantAge, final Integer childCount, final Integer householdCount) {

		final var decisionKey = DECISION_KEY_BY_COST_TYPE.get(costType);
		// A type the rules do not price passes unflagged; one it could not assess (no match, engine down) is let
		// through but flagged, so it never looks rule-approved.
		if (decisionKey == null) {
			return new ExpenseVerdict(appliedAmount, bucketForCostType(costType), false, null);
		}

		try {
			final var variables = new HashMap<String, Object>();
			variables.put("ansoktBelopp", Optional.ofNullable(appliedAmount).orElse(BigDecimal.ZERO));
			variables.put("godkandForra", Optional.ofNullable(previousApproved).orElse(NO_HISTORY));
			variables.put("sokandeAlder", Optional.ofNullable(applicantAge).orElse(0));
			variables.put("antalBarn", Optional.ofNullable(childCount).orElse(0));
			variables.put("antalIHushallet", Optional.ofNullable(householdCount).orElse(1));

			final var rows = processService.evaluateDecision(municipalityId, decisionKey, variables);
			if (rows.isEmpty()) {
				LOG.warn("Expense rules ({}) matched no rule — flagging the cost for manual review", decisionKey);
				return new ExpenseVerdict(appliedAmount, bucketForCostType(costType), true, RULE_NO_MATCH);
			}
			final var row = rows.getFirst();
			final var approved = row.get(OUTPUT_APPROVED_AMOUNT);
			final var amount = Optional.ofNullable(approved).map(value -> new BigDecimal(value.toString())).orElse(appliedAmount);
			final var bucket = Optional.ofNullable(row.get(OUTPUT_BUCKET)).map(Object::toString).orElseGet(() -> bucketForCostType(costType));
			return new ExpenseVerdict(amount, bucket, Boolean.TRUE.equals(row.get(OUTPUT_VARNING)), str(row.get(OUTPUT_REGEL)));
		} catch (final RuntimeException e) {
			LOG.warn("Expense rules ({}) unavailable — passing the applied amount through, flagged for manual review", decisionKey, e);
			return new ExpenseVerdict(appliedAmount, bucketForCostType(costType), true, RULE_UNAVAILABLE);
		}
	}

	private static String str(final Object value) {
		return Optional.ofNullable(value).map(Object::toString).orElse(null);
	}
}
