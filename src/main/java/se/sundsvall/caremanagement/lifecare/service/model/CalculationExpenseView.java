package se.sundsvall.caremanagement.lifecare.service.model;

import java.math.BigDecimal;

public record CalculationExpenseView(
	String type,
	BigDecimal appliedAmount,
	BigDecimal approvedAmount) {
}
