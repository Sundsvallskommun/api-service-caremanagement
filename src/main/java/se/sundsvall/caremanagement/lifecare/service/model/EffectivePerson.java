package se.sundsvall.caremanagement.lifecare.service.model;

import java.time.LocalDate;

public record EffectivePerson(
	String partyId,
	Integer numberOfDays,
	LocalDate deviationFromDate,
	LocalDate deviationToDate) {
}
