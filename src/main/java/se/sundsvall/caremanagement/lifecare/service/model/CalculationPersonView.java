package se.sundsvall.caremanagement.lifecare.service.model;

import java.math.BigDecimal;

public record CalculationPersonView(
	String name,
	BigDecimal amount,
	String deviationFromDate,
	String deviationToDate) {
}
