package se.sundsvall.caremanagement.lifecare.service.model;

import java.util.List;

public record Completeness(
	boolean informationComplete,
	List<String> missingIncomeTypes) {
}
