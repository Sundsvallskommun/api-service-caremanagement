package se.sundsvall.caremanagement.lifecare.service;

import java.time.YearMonth;
import java.util.Set;

public record LifecareCaseSummary(
	boolean hasFootprint,
	Boolean hasOpenCase,
	Set<YearMonth> decisionMonths,
	YearMonth latestDecisionPeriod,
	boolean hasCalculation,
	boolean hasCoApplicant) {

	public static LifecareCaseSummary none() {
		return new LifecareCaseSummary(false, null, Set.of(), null, false, false);
	}
}
