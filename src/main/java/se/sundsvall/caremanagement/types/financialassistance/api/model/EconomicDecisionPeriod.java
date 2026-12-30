package se.sundsvall.caremanagement.types.financialassistance.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

@Schema(description = "A period Arbetsförmedlingen reports an economic decision for, as read from SSBTEK.")
public record EconomicDecisionPeriod(

	@Schema(description = "Start of the decision period", examples = "2026-08-01") LocalDate fromDate,

	@Schema(description = "End of the decision period; null for an open period", examples = "2026-12-31") LocalDate toDate) {
}
