package se.sundsvall.caremanagement.lifecare.service.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ClassifiedIncome(
	SsbtekIncome income,
	@JsonProperty("atgard") String action,
	@JsonProperty("normberakning") String calculation,
	@JsonProperty("varning") boolean warning,
	@JsonProperty("regel") String rule,
	// Boolean, not boolean: an older engine sends no key at all, so the two services can be deployed in either order.
	@JsonProperty("jamforelseperiod") Boolean fromComparisonPeriod) {

	public ClassifiedIncome(final SsbtekIncome income, final String action, final String calculation,
		final boolean warning, final String rule) {
		this(income, action, calculation, warning, rule, false);
	}

	public boolean isFromComparisonPeriod() {
		return Boolean.TRUE.equals(fromComparisonPeriod);
	}
}
