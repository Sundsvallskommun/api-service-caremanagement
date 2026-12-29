package se.sundsvall.caremanagement.lifecare.service.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// FamilyCare's read model has no member role, day count or custom household size, so those cannot be copied.
public record PreviousFamily(List<Member> members, boolean complete, BigDecimal commonHouseholdCost) {

	public record Member(String partyId, String name, LocalDate deviationFrom, LocalDate deviationTo) {

		public boolean hasDeviation() {
			return (deviationFrom != null) || (deviationTo != null);
		}
	}

	public static PreviousFamily empty() {
		return new PreviousFamily(List.of(), true, null);
	}

	public boolean isEmpty() {
		return members.isEmpty();
	}
}
