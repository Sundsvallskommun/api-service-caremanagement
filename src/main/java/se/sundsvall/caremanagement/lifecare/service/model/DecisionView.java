package se.sundsvall.caremanagement.lifecare.service.model;

import java.math.BigDecimal;
import java.util.List;

public record DecisionView(
	Integer id,
	String date,
	String type,
	String fromDate,
	String toDate,
	String reason,
	String decisionMaker,
	String organization,
	Integer serviceId,
	BigDecimal amount,
	String coApplicant,
	String reasonCoApplicant,
	List<DecisionPersonView> persons) {
}
