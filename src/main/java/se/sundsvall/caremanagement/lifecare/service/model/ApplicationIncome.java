package se.sundsvall.caremanagement.lifecare.service.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ApplicationIncome(
	String incomeType,
	String recipient,
	BigDecimal amount,
	LocalDate date,
	String label) {
}
