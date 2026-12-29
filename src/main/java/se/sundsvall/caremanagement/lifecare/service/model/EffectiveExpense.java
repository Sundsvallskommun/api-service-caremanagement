package se.sundsvall.caremanagement.lifecare.service.model;

import java.math.BigDecimal;

public record EffectiveExpense(
	String costType,
	String bucket,
	BigDecimal appliedAmount,
	BigDecimal approvedAmount,
	String note) {
}
