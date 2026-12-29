package se.sundsvall.caremanagement.lifecare.service.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

public record SsbtekIncome(
	@JsonProperty("forman") String benefit,
	@JsonProperty("delforman") String subBenefit,
	@JsonProperty("beloppstyp") String amountType,
	BigDecimal netAmount,
	LocalDate period,
	@JsonProperty("periodFran") LocalDate periodFrom,
	@JsonProperty("periodTill") LocalDate periodTo,
	// Decimal: SSBTEK types the days as xs:decimal and FK sends partial parental-benefit days.
	@JsonProperty("dagar") BigDecimal days,
	ApplicantRole role,
	String partyId) {

	public SsbtekIncome(final String benefit, final String subBenefit, final String amountType, final BigDecimal netAmount, final LocalDate period,
		final LocalDate periodFrom, final LocalDate periodTo, final BigDecimal days, final ApplicantRole role) {
		this(benefit, subBenefit, amountType, netAmount, period, periodFrom, periodTo, days, role, null);
	}

	public String childSuffix(final Map<String, String> childNames) {
		if (role != ApplicantRole.CHILD) {
			return "";
		}
		return Optional.ofNullable(partyId)
			.map(Optional.ofNullable(childNames).orElseGet(Map::of)::get)
			.filter(name -> !name.isBlank())
			.map(name -> " (barn: " + name + ")")
			.orElse(" (barn)");
	}

	public SsbtekIncome(final String benefit, final String subBenefit, final String amountType,
		final BigDecimal netAmount, final LocalDate period, final ApplicantRole role) {
		this(benefit, subBenefit, amountType, netAmount, period, null, null, null, role, null);
	}
}
