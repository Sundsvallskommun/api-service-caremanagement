package se.sundsvall.caremanagement.lifecare.service.model;

import java.time.LocalDate;

public record CalculationHeader(
	Integer normId,
	LocalDate calculationFromDate,
	LocalDate calculationToDate,
	LocalDate calculationDate,
	Boolean hasCustomHouseholdSize,
	Integer householdSize,
	Integer serviceId) {
}
