package se.sundsvall.caremanagement.types.financialassistance.api.model;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Objects;

@Schema(description = "The SSBTEK facts for the daily allowance day check: Arbetsförmedlingen's economic decision periods and "
	+ "Försäkringskassan's consumed job and development guarantee days. A null field means it was not read, and the "
	+ "day check is then not made.")
public class DayCheckBasis {

	@ArraySchema(schema = @Schema(implementation = EconomicDecisionPeriod.class),
		arraySchema = @Schema(description = "Arbetsförmedlingen's economic decision periods. Empty when Arbetsförmedlingen reports no decision; null when "
			+ "it was not read or could not answer."))
	private List<EconomicDecisionPeriod> economicDecisionPeriods;

	@Schema(description = "The days Försäkringskassan reports as consumed in the job and development guarantee; null when not read", examples = "212")
	private Integer consumedDays;

	@Schema(description = "Whether Försäkringskassan reports all job and development guarantee days used up. False when Försäkringskassan "
		+ "answered without such days; null when not read.", examples = "false")
	private Boolean allDaysConsumed;

	public static DayCheckBasis create() {
		return new DayCheckBasis();
	}

	public List<EconomicDecisionPeriod> getEconomicDecisionPeriods() {
		return economicDecisionPeriods;
	}

	public void setEconomicDecisionPeriods(final List<EconomicDecisionPeriod> economicDecisionPeriods) {
		this.economicDecisionPeriods = economicDecisionPeriods;
	}

	public DayCheckBasis withEconomicDecisionPeriods(final List<EconomicDecisionPeriod> economicDecisionPeriods) {
		this.economicDecisionPeriods = economicDecisionPeriods;
		return this;
	}

	public Integer getConsumedDays() {
		return consumedDays;
	}

	public void setConsumedDays(final Integer consumedDays) {
		this.consumedDays = consumedDays;
	}

	public DayCheckBasis withConsumedDays(final Integer consumedDays) {
		this.consumedDays = consumedDays;
		return this;
	}

	public Boolean getAllDaysConsumed() {
		return allDaysConsumed;
	}

	public void setAllDaysConsumed(final Boolean allDaysConsumed) {
		this.allDaysConsumed = allDaysConsumed;
	}

	public DayCheckBasis withAllDaysConsumed(final Boolean allDaysConsumed) {
		this.allDaysConsumed = allDaysConsumed;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (o == null || getClass() != o.getClass())
			return false;
		final DayCheckBasis that = (DayCheckBasis) o;
		return Objects.equals(economicDecisionPeriods, that.economicDecisionPeriods) && Objects.equals(consumedDays, that.consumedDays)
			&& Objects.equals(allDaysConsumed, that.allDaysConsumed);
	}

	@Override
	public int hashCode() {
		return Objects.hash(economicDecisionPeriods, consumedDays, allDaysConsumed);
	}

	@Override
	public String toString() {
		return "DayCheckBasis{" +
			"economicDecisionPeriods=" + economicDecisionPeriods +
			", consumedDays=" + consumedDays +
			", allDaysConsumed=" + allDaysConsumed +
			'}';
	}
}
