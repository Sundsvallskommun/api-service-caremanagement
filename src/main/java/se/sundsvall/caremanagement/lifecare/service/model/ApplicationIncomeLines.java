package se.sundsvall.caremanagement.lifecare.service.model;

import java.util.List;

public record ApplicationIncomeLines(
	List<FamilyCareIncomeLine> lines,
	List<ApplicationIncome> untransferable) {
}
