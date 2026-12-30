package se.sundsvall.caremanagement.lifecare.service.model;

import java.math.BigDecimal;
import java.util.Set;

public record PreviousHousehold(
	Set<String> partyIds,
	boolean partyIdsComplete,
	int memberCount,
	BigDecimal normSum,
	BigDecimal housingCost,
	String norm) {

	public static PreviousHousehold empty() {
		return new PreviousHousehold(Set.of(), true, 0, null, null, null);
	}
}
