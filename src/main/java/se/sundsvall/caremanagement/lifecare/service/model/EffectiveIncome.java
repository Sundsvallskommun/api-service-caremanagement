package se.sundsvall.caremanagement.lifecare.service.model;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record EffectiveIncome(
	Integer typeId,
	String typeName,
	BigDecimal applicantAmount,
	OffsetDateTime applicantAmountDate,
	BigDecimal coApplicantAmount,
	OffsetDateTime coApplicantAmountDate,
	String note) {
}
