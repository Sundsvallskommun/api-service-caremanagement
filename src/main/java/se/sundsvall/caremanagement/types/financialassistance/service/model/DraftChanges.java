package se.sundsvall.caremanagement.types.financialassistance.service.model;

import java.util.List;

public record DraftChanges(
	List<String> addedIncomes,
	List<String> droppedIncomes,
	List<String> addedExpenses,
	List<String> droppedExpenses,
	List<String> addedPersons,
	List<String> droppedPersons) {
}
