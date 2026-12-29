package se.sundsvall.caremanagement.types.financialassistance.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Schema(description = "A person's SSBTEK basis for a period, as the composite service answered it, reduced to the payment fields the caseworker's payment view needs.")
public class SsbtekBasis {

	@Schema(description = "Inclusive start of the period the basis covers", examples = "2026-07-01")
	private LocalDate from;

	@Schema(description = "Inclusive end of the period the basis covers", examples = "2026-09-30")
	private LocalDate to;

	@Schema(description = "The answer per responding agency, reduced to the payment fields the caseworker's payment view needs: the "
		+ "payments of fk (Försäkringskassan and Pensionsmyndigheten) and so (the unemployment funds), in the agency's "
		+ "own shape. Personal numbers, names, addresses and the other agencies' answers are dropped. An agency that did "
		+ "not answer, or has nothing to show, may be absent or empty.")
	private Map<String, Map<String, Object>> agencies;

	public static SsbtekBasis create() {
		return new SsbtekBasis();
	}

	public LocalDate getFrom() {
		return from;
	}

	public void setFrom(final LocalDate from) {
		this.from = from;
	}

	public SsbtekBasis withFrom(final LocalDate from) {
		this.from = from;
		return this;
	}

	public LocalDate getTo() {
		return to;
	}

	public void setTo(final LocalDate to) {
		this.to = to;
	}

	public SsbtekBasis withTo(final LocalDate to) {
		this.to = to;
		return this;
	}

	public Map<String, Map<String, Object>> getAgencies() {
		return agencies;
	}

	public void setAgencies(final Map<String, Map<String, Object>> agencies) {
		this.agencies = agencies;
	}

	public SsbtekBasis withAgencies(final Map<String, Map<String, Object>> agencies) {
		this.agencies = agencies;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (this == o) {
			return true;
		}
		if (!(o instanceof final SsbtekBasis that)) {
			return false;
		}
		return Objects.equals(from, that.from) && Objects.equals(to, that.to) && Objects.equals(agencies, that.agencies);
	}

	@Override
	public int hashCode() {
		return Objects.hash(from, to, agencies);
	}

	@Override
	public String toString() {
		// Agency names only: the payloads are a named person's income data and must never reach a log.
		final var agencyNames = Optional.ofNullable(agencies).map(Map::keySet).orElse(null);
		return "SsbtekBasis{from=" + from + ", to=" + to + ", agencies=" + Objects.toString(agencyNames) + "}";
	}
}
