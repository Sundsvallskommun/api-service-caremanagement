package se.sundsvall.caremanagement.lifecare.service.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record FamilyCareIncomeLine(
	Integer typeId,
	String typeName,
	String recipient,
	BigDecimal amount,
	OffsetDateTime date,
	String note) {
}
