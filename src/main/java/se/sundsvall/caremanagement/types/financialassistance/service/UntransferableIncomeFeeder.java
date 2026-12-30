package se.sundsvall.caremanagement.types.financialassistance.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.service.model.ApplicantRole;
import se.sundsvall.caremanagement.lifecare.service.model.ApplicationIncome;
import se.sundsvall.caremanagement.lifecare.service.model.ClassifiedIncome;
import se.sundsvall.caremanagement.lifecare.service.model.SsbtekIncome;

import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.toMap;

@Service
public class UntransferableIncomeFeeder {

	static final String MESSAGE_TEMPLATE = "%s%s i SSBTEK ska tas med i normberäkningen men saknar inkomsttyp i Lifecare (%s) och har inte förts över – för in den för hand";

	static final String APPLICATION_MESSAGE_TEMPLATE = "%s%s i ansökan saknar inkomsttyp i Lifecare och har inte förts över till normberäkningen – för in den för hand";

	private static final String CO_APPLICANT_SUFFIX = " (medsökande)";
	private static final String RECIPIENT_CO_APPLICANT = "CO_APPLICANT";

	public List<WarningService.WarningInput> untransferableIncomeWarnings(final List<ClassifiedIncome> untransferable, final Map<String, String> childNames) {
		return ofNullable(untransferable).orElseGet(List::of).stream()
			.filter(Objects::nonNull)
			.filter(classified -> classified.income() != null)
			.filter(classified -> !normalize(classified.income().benefit()).isEmpty())
			.collect(toMap(UntransferableIncomeFeeder::sourceKey, classified -> classified, (first, duplicate) -> first, LinkedHashMap::new))
			.entrySet().stream()
			.map(entry -> new WarningService.WarningInput(WarningService.TYPE_INCOME_NOT_TRANSFERABLE, entry.getKey(), message(entry.getValue(), childNames)))
			.toList();
	}

	private static String message(final ClassifiedIncome classified, final Map<String, String> childNames) {
		return MESSAGE_TEMPLATE.formatted(classified.income().benefit(), personSuffix(classified.income(), childNames), classified.calculation());
	}

	private static String sourceKey(final ClassifiedIncome classified) {
		final var income = classified.income();
		final var child = ofNullable(income.partyId()).filter(partyId -> income.role() == ApplicantRole.CHILD).map(partyId -> "|" + partyId).orElse("");
		return normalize(income.benefit()) + ofNullable(income.role()).map(role -> "|" + role.name()).orElse("") + child;
	}

	public List<WarningService.WarningInput> untransferableApplicationIncomeWarnings(final List<ApplicationIncome> untransferable) {
		return ofNullable(untransferable).orElseGet(List::of).stream()
			.filter(Objects::nonNull)
			.collect(toMap(UntransferableIncomeFeeder::applicationSourceKey, income -> income, (first, duplicate) -> first, LinkedHashMap::new))
			.entrySet().stream()
			.map(entry -> new WarningService.WarningInput(WarningService.TYPE_INCOME_NOT_TRANSFERABLE, entry.getKey(), applicationMessage(entry.getValue())))
			.toList();
	}

	private static String applicationSourceKey(final ApplicationIncome income) {
		return "application|" + normalize(income.incomeType()) + "|" + applicationRecipient(income);
	}

	private static String applicationMessage(final ApplicationIncome income) {
		final var suffix = ofNullable(income.recipient()).filter(RECIPIENT_CO_APPLICANT::equals).map(_ -> CO_APPLICANT_SUFFIX).orElse("");
		return APPLICATION_MESSAGE_TEMPLATE.formatted(ofNullable(income.label()).orElse(income.incomeType()), suffix);
	}

	private static String applicationRecipient(final ApplicationIncome income) {
		return ofNullable(income.recipient()).filter(RECIPIENT_CO_APPLICANT::equals).orElse("APPLICANT").toLowerCase(Locale.ROOT);
	}

	private static String personSuffix(final SsbtekIncome income, final Map<String, String> childNames) {
		if (income.role() == ApplicantRole.CO_APPLICANT) {
			return CO_APPLICANT_SUFFIX;
		}
		return income.childSuffix(childNames);
	}

	private static String normalize(final String value) {
		return ofNullable(value).map(text -> text.trim().toLowerCase(Locale.ROOT)).orElse("");
	}
}
