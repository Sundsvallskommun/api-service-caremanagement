package se.sundsvall.caremanagement.lifecare.service.model;

import generated.se.sundsvall.lifecareintegrator.CalculationExpenseRequest;
import generated.se.sundsvall.lifecareintegrator.CalculationIncomeRequest;
import generated.se.sundsvall.lifecareintegrator.CalculationPersonRequest;
import java.util.List;

public record CalculationSections(
	List<CalculationIncomeRequest> incomes,
	List<CalculationExpenseRequest> expenses,
	List<CalculationExpenseRequest> specialExpenses,
	List<CalculationPersonRequest> persons,
	CalculationHeader header) {
}
