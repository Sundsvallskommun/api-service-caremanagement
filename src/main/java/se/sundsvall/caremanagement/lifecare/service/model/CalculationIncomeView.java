package se.sundsvall.caremanagement.lifecare.service.model;

import java.math.BigDecimal;

public record CalculationIncomeView(
	String type,
	BigDecimal amountApplicant,
	String applicantSearchDate,
	BigDecimal amountCoApplicant,
	String coApplicantSearchDate) {
}
