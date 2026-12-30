package se.sundsvall.caremanagement.lifecare.service.model;

import java.math.BigDecimal;
import java.util.List;

public record CalculationView(
	Integer id,
	String norm,
	String fromDate,
	String toDate,
	BigDecimal incomeSum,
	BigDecimal expenseSum,
	BigDecimal specialExpenseSum,
	BigDecimal normSum,
	BigDecimal commonHouseholdCost,
	BigDecimal familyCost,
	BigDecimal balance,
	BigDecimal totalSum,
	Boolean isFinal,
	List<CalculationPersonView> persons,
	List<CalculationIncomeView> incomes,
	List<CalculationExpenseView> expenses,
	List<CalculationExpenseView> specialExpenses) {
}
