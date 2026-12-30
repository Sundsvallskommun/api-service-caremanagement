package se.sundsvall.caremanagement.lifecare.service.model;

import java.math.BigDecimal;
import java.util.List;
import se.sundsvall.caremanagement.lifecare.service.mapper.MapperUtil;

public record IncomeTypeTotal(
	String typeName,
	BigDecimal amount,
	List<String> benefits) {

	public String key() {
		return MapperUtil.normalize(typeName);
	}
}
