package se.sundsvall.caremanagement.types.financialassistance.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.service.model.ClassifiedIncome;
import se.sundsvall.caremanagement.lifecare.service.model.SsbtekIncome;

import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.toMap;

@Service
public class LateTransferFeeder {

	static final String MESSAGE_TEMPLATE = "%s i SSBTEK från föregående månad var inte överförd till normberäkningen men har nu förts över – kontrollera om den ska vara med i normberäkningen";

	public List<WarningService.WarningInput> lateTransferWarnings(final List<ClassifiedIncome> lateTransferred) {
		return ofNullable(lateTransferred).orElseGet(List::of).stream()
			.filter(Objects::nonNull)
			.map(ClassifiedIncome::income)
			.filter(Objects::nonNull)
			.map(SsbtekIncome::benefit)
			.filter(benefit -> !normalize(benefit).isEmpty())
			// One warning per benefit, named as SSBTEK spells it so the caseworker recognises it in the answer.
			.collect(toMap(LateTransferFeeder::normalize, benefit -> benefit, (first, duplicate) -> first, LinkedHashMap::new))
			.values().stream()
			.map(benefit -> new WarningService.WarningInput(WarningService.TYPE_INCOME_TRANSFERRED_LATE,
				normalize(benefit), MESSAGE_TEMPLATE.formatted(benefit)))
			.toList();
	}

	private static String normalize(final String value) {
		return ofNullable(value).map(text -> text.trim().toLowerCase(Locale.ROOT)).orElse("");
	}
}
