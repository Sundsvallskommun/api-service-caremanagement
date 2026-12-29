package se.sundsvall.caremanagement.types.financialassistance.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.service.model.ApplicationIncome;
import se.sundsvall.caremanagement.lifecare.service.model.FamilyCareIncomeLine;
import se.sundsvall.caremanagement.lifecare.service.model.PreviousFamily;
import se.sundsvall.caremanagement.lifecare.service.model.PreviousHousehold;
import se.sundsvall.caremanagement.stakeholders.api.model.Stakeholder;
import se.sundsvall.caremanagement.stakeholders.service.StakeholderService;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaChild;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaCost;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaNormExpenseEntity;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaNormIncomeEntity;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaNormPersonEntity;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaPerson;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;

import static java.util.Optional.ofNullable;
import static org.springframework.util.StringUtils.hasText;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceLabels.applicationIncomeDisplayName;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceLabels.costDisplayName;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceLabels.roleDisplayName;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.ORIGIN_APPLICATION;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.ORIGIN_SYSTEM;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.RECIPIENT_APPLICANT;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.RECIPIENT_CO_APPLICANT;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.ROLE_CHILD;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.ROLE_VISITATION_CHILD;
import static se.sundsvall.caremanagement.types.financialassistance.service.WarningService.TYPE_COMMON_HOUSEHOLD_COST_CHECK;
import static se.sundsvall.caremanagement.types.financialassistance.service.WarningService.TYPE_FAMILY_DEVIATING_PERIOD;
import static se.sundsvall.caremanagement.types.financialassistance.service.WarningService.TYPE_FAMILY_DIFFERS_FROM_APPLICATION;

@Service
public class CalculationFeeder {

	private static final Logger LOG = LoggerFactory.getLogger(CalculationFeeder.class);

	private static final int FULL_MONTH_DAYS = 30;
	private static final String RESIDENCE_FULL_TIME = "FULL_TIME";
	private static final String COST_TYPE_RENT = "RENT";
	private static final String CHANGE_HOUSING_COST = "HOUSING_COST";
	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

	static final String SOURCE_KEY_FAMILY_NOT_COPIED = "family-not-copied";
	static final String SOURCE_KEY_COMMON_HOUSEHOLD_COST = "common-household-cost";
	static final String WARNING_FAMILY_NOT_COPIED = "Familjen i föregående normberäkning kunde inte läsas helt – hushållet är taget från ansökan, kontrollera det mot Lifecare";
	static final String WARNING_NOT_IN_APPLICATION = "%s finns i föregående normberäkning men inte i ansökan – kontrollera om personen ska ingå i beräkningen";
	static final String WARNING_NOT_IN_PREVIOUS = "%s finns i ansökan men inte i föregående normberäkning – lägg till personen i beräkningen om den ska ingå";
	static final String WARNING_DEVIATING_PERIOD = "%s ingick i föregående normberäkning med avvikande period %s–%s – kontrollera omfattningen";
	static final String WARNING_COMMON_HOUSEHOLD_COST = "Föregående normberäkning hade gemensamma hushållskostnader på %s kronor för %d personer, ansökan har %d – kontrollera hushållsstorleken";

	private final ExpenseRulesService expenseRulesService;
	private final RenewalDeltaService renewalDeltaService;
	private final StakeholderService stakeholderService;

	CalculationFeeder(final ExpenseRulesService expenseRulesService, final RenewalDeltaService renewalDeltaService, final StakeholderService stakeholderService) {
		this.expenseRulesService = expenseRulesService;
		this.renewalDeltaService = renewalDeltaService;
		this.stakeholderService = stakeholderService;
	}

	public record ExpenseFeed(List<FaNormExpenseEntity> rows, List<WarningService.WarningInput> warnings) {}

	public List<FaNormIncomeEntity> incomeRows(final String errandId, final List<FamilyCareIncomeLine> lines) {
		return incomeRows(errandId, lines, ORIGIN_SYSTEM);
	}

	// Kept apart from the SSBTEK rows, so the SSBTEK comparison only ever sees what SSBTEK reported.
	public List<FaNormIncomeEntity> applicationIncomeRows(final String errandId, final List<FamilyCareIncomeLine> lines) {
		return incomeRows(errandId, lines, ORIGIN_APPLICATION);
	}

	public List<ApplicationIncome> applicationIncomes(final FinancialAssistanceEntity errand) {
		return ofNullable(errand.getIncomes()).orElseGet(List::of).stream()
			.filter(Objects::nonNull)
			.map(income -> new ApplicationIncome(income.getIncomeType(), income.getRecipient(), income.getAmount(), income.getIncomeDate(),
				applicationIncomeDisplayName(income.getIncomeType())))
			.toList();
	}

	// Amounts per type and recipient are summed: the application path sends one line per declared income, not one per
	// recipient.
	private List<FaNormIncomeEntity> incomeRows(final String errandId, final List<FamilyCareIncomeLine> lines, final String origin) {
		final var byType = ofNullable(lines).orElseGet(List::of).stream()
			.filter(line -> line.typeId() != null)
			.collect(Collectors.groupingBy(FamilyCareIncomeLine::typeId, LinkedHashMap::new, Collectors.toList()));

		return byType.entrySet().stream().map(entry -> {
			final var group = entry.getValue();
			final var applicant = recipientLines(group, RECIPIENT_APPLICANT);
			final var coApplicant = recipientLines(group, RECIPIENT_CO_APPLICANT);
			final var any = group.getFirst();
			return FaNormIncomeEntity.create()
				.withErrandId(errandId).withOrigin(origin)
				.withTypeId(entry.getKey()).withTypeName(any.typeName())
				.withApplicantProcessAmount(sumAmounts(applicant))
				.withApplicantAmountDate(firstDate(applicant))
				.withCoapplicantProcessAmount(sumAmounts(coApplicant))
				.withCoapplicantAmountDate(firstDate(coApplicant))
				.withNote(any.note());
		}).toList();
	}

	private static List<FamilyCareIncomeLine> recipientLines(final List<FamilyCareIncomeLine> group, final String recipient) {
		return group.stream().filter(line -> recipient.equals(line.recipient())).toList();
	}

	private static BigDecimal sumAmounts(final List<FamilyCareIncomeLine> lines) {
		if (lines.isEmpty()) {
			return null;
		}
		return lines.stream()
			.map(FamilyCareIncomeLine::amount)
			.filter(Objects::nonNull)
			.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private static OffsetDateTime firstDate(final List<FamilyCareIncomeLine> lines) {
		return lines.stream().findFirst().map(FamilyCareIncomeLine::date).orElse(null);
	}

	public ExpenseFeed expenseFeed(final String municipalityId, final String errandId, final FinancialAssistanceEntity errand,
		final Map<String, BigDecimal> previousAmounts, final Integer applicantAge) {

		final var childCount = ofNullable(errand.getChildren()).orElseGet(List::of).size();
		final var householdCount = householdSize(errand);
		final var previous = ofNullable(previousAmounts).orElseGet(Map::of);

		final var rows = new ArrayList<FaNormExpenseEntity>();
		final var warnings = new ArrayList<WarningService.WarningInput>();

		ofNullable(errand.getCosts()).orElseGet(List::of).forEach(cost -> {
			final var previousApproved = previous.get(cost.getCostType());
			final var verdict = expenseRulesService.verdict(municipalityId, cost.getCostType(), cost.getAppliedAmount(),
				previousApproved, applicantAge, childCount, householdCount);
			rows.add(FaNormExpenseEntity.create()
				.withErrandId(errandId).withOrigin(ORIGIN_SYSTEM)
				.withCostType(cost.getCostType()).withOtherSubType(cost.getOtherSubType()).withSpecification(cost.getSpecification())
				.withAppliedAmount(cost.getAppliedAmount()).withProcessAmount(verdict.processAmount()).withBucket(verdict.bucket()));
			warnings.addAll(expenseWarnings(cost, verdict));
		});

		return new ExpenseFeed(List.copyOf(rows), List.copyOf(warnings));
	}

	private static Integer householdSize(final FinancialAssistanceEntity errand) {
		final var declared = errand.getHousingPersonCount();
		if (declared != null) {
			return declared;
		}
		final var persons = ofNullable(errand.getPersons()).orElseGet(List::of).size();
		final var children = ofNullable(errand.getChildren()).orElseGet(List::of).size();
		return persons + children;
	}

	private static List<WarningService.WarningInput> expenseWarnings(final FaCost cost, final ExpenseRulesService.ExpenseVerdict verdict) {
		final var warnings = new ArrayList<WarningService.WarningInput>();
		final var sourceKey = expenseSourceKey(cost);
		final var label = expenseLabel(cost);

		if (verdict.warning()) {
			final var reason = ofNullable(verdict.rule()).filter(text -> !text.isBlank()).orElse("Utgiften kräver en manuell skälighetsbedömning");
			warnings.add(new WarningService.WarningInput(WarningService.TYPE_EXPENSE_REVIEW, sourceKey, label + ": " + reason));
		}
		return warnings;
	}

	private static String expenseSourceKey(final FaCost cost) {
		final var sub = cost.getOtherSubType();
		if ((sub == null) || sub.isBlank()) {
			return orEmpty(cost.getCostType());
		}
		return orEmpty(cost.getCostType()) + ":" + sub;
	}

	private static String expenseLabel(final FaCost cost) {
		final var label = ofNullable(costDisplayName(cost.getCostType())).orElseGet(() -> orEmpty(cost.getCostType()));
		final var sub = cost.getOtherSubType();
		if ((sub == null) || sub.isBlank()) {
			return label;
		}
		return label + " (" + sub + ")";
	}

	private static String plain(final BigDecimal amount) {
		return amount.stripTrailingZeros().toPlainString();
	}

	private static String orEmpty(final String value) {
		return ofNullable(value).orElse("");
	}

	public List<FaNormPersonEntity> personRows(final String municipalityId, final String namespace, final String errandId, final FinancialAssistanceEntity errand,
		final Map<String, BigDecimal> previousAmounts, final PreviousFamily previousFamily) {

		final var names = householdNames(municipalityId, namespace, errandId);
		final var amounts = ofNullable(previousAmounts).orElseGet(Map::of);
		final var family = ofNullable(previousFamily).orElseGet(PreviousFamily::empty);
		// The renewal rules copy the family from the previous calculation, but only a complete one: a household short of
		// a member it cannot name must not silently become the calculation.
		if (family.isEmpty() || !family.complete()) {
			return applicationRows(errandId, errand, names, amounts);
		}
		return family.members().stream()
			.map(member -> familyRow(errandId, errand, names, amounts, member))
			.toList();
	}

	private static List<FaNormPersonEntity> applicationRows(final String errandId, final FinancialAssistanceEntity errand, final Map<String, String> names,
		final Map<String, BigDecimal> amounts) {

		final var rows = new ArrayList<FaNormPersonEntity>();
		ofNullable(errand.getPersons()).orElseGet(List::of).forEach(person -> rows.add(FaNormPersonEntity.create()
			.withErrandId(errandId).withOrigin(ORIGIN_SYSTEM)
			.withPartyId(person.getPartyId()).withRole(person.getRole()).withName(nameFor(names, person.getRole()))
			.withProcessDays(FULL_MONTH_DAYS).withIncluded(true).withAmount(amountFor(amounts, person.getPartyId()))));

		ofNullable(errand.getChildren()).orElseGet(List::of).forEach(child -> rows.add(FaNormPersonEntity.create()
			.withErrandId(errandId).withOrigin(ORIGIN_SYSTEM)
			.withPartyId(child.getPartyId()).withRole(childRole(child.getResidenceExtent())).withName(childName(child.getFirstName(), child.getLastName()))
			.withProcessDays(ofNullable(child.getDaysInHome()).orElse(FULL_MONTH_DAYS)).withIncluded(true)
			.withAmount(amountFor(amounts, child.getPartyId()))));

		return rows;
	}

	private static FaNormPersonEntity familyRow(final String errandId, final FinancialAssistanceEntity errand, final Map<String, String> names,
		final Map<String, BigDecimal> amounts, final PreviousFamily.Member member) {

		final var row = FaNormPersonEntity.create()
			.withErrandId(errandId).withOrigin(ORIGIN_SYSTEM)
			.withPartyId(member.partyId()).withName(member.name())
			.withProcessDays(FULL_MONTH_DAYS).withIncluded(true).withAmount(amountFor(amounts, member.partyId()));

		applicationPerson(errand, member.partyId()).ifPresent(person -> row
			.withRole(person.getRole())
			.withName(ofNullable(nameFor(names, person.getRole())).orElse(member.name())));
		applicationChild(errand, member.partyId()).ifPresent(child -> row
			.withRole(childRole(child.getResidenceExtent()))
			.withName(Optional.of(childName(child.getFirstName(), child.getLastName())).filter(name -> hasText(name)).orElse(member.name()))
			.withProcessDays(ofNullable(child.getDaysInHome()).orElse(FULL_MONTH_DAYS)));
		return row;
	}

	public List<WarningService.WarningInput> familyWarnings(final FinancialAssistanceEntity errand, final PreviousFamily previousFamily) {
		final var family = ofNullable(previousFamily).orElseGet(PreviousFamily::empty);
		if (family.isEmpty()) {
			return List.of();
		}
		if (!family.complete()) {
			return List.of(new WarningService.WarningInput(TYPE_FAMILY_DIFFERS_FROM_APPLICATION, SOURCE_KEY_FAMILY_NOT_COPIED, WARNING_FAMILY_NOT_COPIED));
		}

		final var warnings = new ArrayList<WarningService.WarningInput>();
		family.members().stream()
			.filter(member -> applicationPerson(errand, member.partyId()).isEmpty() && applicationChild(errand, member.partyId()).isEmpty())
			.forEach(member -> warnings.add(new WarningService.WarningInput(TYPE_FAMILY_DIFFERS_FROM_APPLICATION, "not-in-application:" + member.partyId(),
				WARNING_NOT_IN_APPLICATION.formatted(displayName(member.name())))));

		final var previousIds = family.members().stream().map(PreviousFamily.Member::partyId).collect(Collectors.toSet());
		ofNullable(errand.getPersons()).orElseGet(List::of).stream()
			.filter(person -> !previousIds.contains(person.getPartyId()))
			.forEach(person -> warnings.add(new WarningService.WarningInput(TYPE_FAMILY_DIFFERS_FROM_APPLICATION,
				"not-in-previous:" + ofNullable(person.getPartyId()).orElse(person.getRole()),
				WARNING_NOT_IN_PREVIOUS.formatted(ofNullable(roleDisplayName(person.getRole())).orElse("En hushållsmedlem")))));
		ofNullable(errand.getChildren()).orElseGet(List::of).stream()
			.filter(child -> !previousIds.contains(child.getPartyId()))
			.forEach(child -> {
				final var name = childName(child.getFirstName(), child.getLastName());
				warnings.add(new WarningService.WarningInput(TYPE_FAMILY_DIFFERS_FROM_APPLICATION,
					"not-in-previous:" + ofNullable(child.getPartyId()).filter(id -> hasText(id)).orElse(name),
					WARNING_NOT_IN_PREVIOUS.formatted(displayName(name))));
			});

		family.members().stream()
			.filter(PreviousFamily.Member::hasDeviation)
			.forEach(member -> warnings.add(new WarningService.WarningInput(TYPE_FAMILY_DEVIATING_PERIOD, "deviation:" + member.partyId(),
				WARNING_DEVIATING_PERIOD.formatted(displayName(member.name()), dateText(member.deviationFrom()), dateText(member.deviationTo())))));
		return warnings;
	}

	// FamilyCare's read model does not say whether a custom household size was set, so only a head-count difference can
	// be flagged. Compared against the application: the person rows are the previous members and could never differ.
	public List<WarningService.WarningInput> commonHouseholdCostWarnings(final PreviousFamily previousFamily, final FinancialAssistanceEntity errand) {
		final var family = ofNullable(previousFamily).orElseGet(PreviousFamily::empty);
		final var cost = family.commonHouseholdCost();
		final var applicationCount = applicationHouseholdSize(errand);
		if (family.isEmpty() || (cost == null) || (cost.signum() <= 0) || (family.members().size() == applicationCount)) {
			return List.of();
		}
		return List.of(new WarningService.WarningInput(TYPE_COMMON_HOUSEHOLD_COST_CHECK, SOURCE_KEY_COMMON_HOUSEHOLD_COST,
			WARNING_COMMON_HOUSEHOLD_COST.formatted(cost.setScale(0, RoundingMode.HALF_UP).toPlainString(), family.members().size(), applicationCount)));
	}

	private static int applicationHouseholdSize(final FinancialAssistanceEntity errand) {
		return ofNullable(errand)
			.map(entity -> ofNullable(entity.getPersons()).orElseGet(List::of).size() + ofNullable(entity.getChildren()).orElseGet(List::of).size())
			.orElse(0);
	}

	private static Optional<FaPerson> applicationPerson(final FinancialAssistanceEntity errand, final String partyId) {
		return ofNullable(errand.getPersons()).orElseGet(List::of).stream()
			.filter(person -> hasText(partyId) && partyId.equals(person.getPartyId()))
			.findFirst();
	}

	private static Optional<FaChild> applicationChild(final FinancialAssistanceEntity errand, final String partyId) {
		return ofNullable(errand.getChildren()).orElseGet(List::of).stream()
			.filter(child -> hasText(partyId) && partyId.equals(child.getPartyId()))
			.findFirst();
	}

	private static String displayName(final String name) {
		return Optional.ofNullable(name).filter(text -> hasText(text)).orElse("En hushållsmedlem");
	}

	private static String dateText(final LocalDate date) {
		return ofNullable(date).map(LocalDate::toString).orElse("");
	}

	private static BigDecimal amountFor(final Map<String, BigDecimal> amounts, final String partyId) {
		if (!hasText(partyId)) {
			return null;
		}
		return amounts.get(partyId);
	}

	private Map<String, String> householdNames(final String municipalityId, final String namespace, final String errandId) {
		try {
			return stakeholderService.readAll(municipalityId, namespace, errandId).stream()
				.filter(stakeholder -> hasText(stakeholder.getRole()))
				.filter(stakeholder -> hasText(stakeholderName(stakeholder)))
				.collect(Collectors.toMap(Stakeholder::getRole, CalculationFeeder::stakeholderName, (first, _) -> first));
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the errand's stakeholders for the household member names", e);
			return Map.of();
		}
	}

	private static String nameFor(final Map<String, String> names, final String role) {
		// Map.of() rejects a null key.
		if (!hasText(role)) {
			return null;
		}
		return names.get(role);
	}

	private static String stakeholderName(final Stakeholder stakeholder) {
		if (hasText(stakeholder.getOrganizationName())) {
			return stakeholder.getOrganizationName().trim();
		}
		return Stream.of(stakeholder.getFirstName(), stakeholder.getLastName())
			.filter(part -> hasText(part))
			.map(String::trim)
			.collect(Collectors.joining(" "));
	}

	public List<WarningService.WarningInput> housingDeltaWarnings(final String municipalityId, final FinancialAssistanceEntity errand,
		final PreviousHousehold previous) {

		if ((previous == null) || (previous.memberCount() == 0)) {
			return List.of();
		}

		final var warnings = new ArrayList<WarningService.WarningInput>();
		housingCostWarning(municipalityId, errand, previous).ifPresent(warnings::add);
		return List.copyOf(warnings);
	}

	private Optional<WarningService.WarningInput> housingCostWarning(final String municipalityId, final FinancialAssistanceEntity errand,
		final PreviousHousehold previous) {

		final var previousCost = previous.housingCost();
		if ((previousCost == null) || (previousCost.signum() <= 0)) {
			return Optional.empty();
		}

		final var currentRent = currentRent(errand);
		final var percent = currentRent.subtract(previousCost).multiply(HUNDRED).divide(previousCost, 0, RoundingMode.HALF_UP);

		final var verdict = renewalDeltaService.classify(municipalityId, CHANGE_HOUSING_COST, 0, percent);
		if (!verdict.warning()) {
			return Optional.empty();
		}

		final String sign;
		if (percent.signum() >= 0) {
			sign = "+";
		} else {
			sign = "";
		}
		final var detail = "Boendekostnaden har ändrats " + sign + percent + "% (tidigare " + plain(previousCost) + " kr → nu " + plain(currentRent) + " kr)";
		return Optional.of(new WarningService.WarningInput(WarningService.TYPE_HOUSING_COST_CHANGE, "housing-cost", withRule(detail, verdict.rule())));
	}

	private static BigDecimal currentRent(final FinancialAssistanceEntity errand) {
		return ofNullable(errand.getCosts()).orElseGet(List::of).stream()
			.filter(cost -> COST_TYPE_RENT.equals(cost.getCostType()))
			.map(FaCost::getAppliedAmount)
			.filter(Objects::nonNull)
			.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private static String withRule(final String detail, final String rule) {
		if ((rule == null) || rule.isBlank()) {
			return detail;
		}
		return detail + " — " + rule;
	}

	private static String childRole(final String residenceExtent) {
		if ((residenceExtent == null) || RESIDENCE_FULL_TIME.equals(residenceExtent)) {
			return ROLE_CHILD;
		}
		return ROLE_VISITATION_CHILD;
	}

	private static String childName(final String firstName, final String lastName) {
		return Stream.of(firstName, lastName)
			.filter(part -> (part != null) && !part.isBlank())
			.collect(Collectors.joining(" "));
	}
}
