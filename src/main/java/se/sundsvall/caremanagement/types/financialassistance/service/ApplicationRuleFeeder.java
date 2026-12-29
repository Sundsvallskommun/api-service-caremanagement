package se.sundsvall.caremanagement.types.financialassistance.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.attachments.service.AttachmentService;
import se.sundsvall.caremanagement.lifecare.service.model.PreviousHousehold;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaChild;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaIncome;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaPerson;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaPlanning;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;

import static java.lang.Boolean.TRUE;
import static java.util.Optional.ofNullable;
import static java.util.stream.Collectors.toCollection;
import static org.springframework.util.StringUtils.hasText;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceLabels.normTypeDisplayName;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceLabels.roleDisplayName;

@Service
public class ApplicationRuleFeeder {

	private static final String QUESTION_CHILD_RESIDENCE_EXTENT = "BARN_BOENDE_OMFATTNING";
	private static final String QUESTION_CHILDREN_RESIDENCE_CHANGED = "BARN_BOENDE_ANDRAT";
	private static final String QUESTION_HOUSING_CHANGED = "BOENDESITUATION_ANDRAD";
	private static final String QUESTION_INCOME_TYPE = "INKOMST_TYP";
	private static final String QUESTION_PENDING_BENEFIT = "NY_ERSATTNING_SOKT";
	private static final String QUESTION_NEW_ASSETS = "NYA_TILLGANGAR";
	private static final String QUESTION_PLANNING = "PLANERING";
	private static final String QUESTION_PAYMENT_SAME_AS_PREVIOUS = "SAMMA_UTBETALNINGSSATT";
	private static final String QUESTION_ATTACHMENTS = "BILAGOR";
	private static final String QUESTION_STAY_IN_MUNICIPALITY = "VISTELSE_SUNDSVALL";

	private static final String COMPARISON_CHILDREN = "BARN_PERSONNUMMER";
	private static final String COMPARISON_HOUSEHOLD_COUNT = "ANTAL_I_BOSTADEN";
	private static final String COMPARISON_NORM = "NORM";

	private static final String ANSWER_YES = "JA";
	private static final String ANSWER_NO = "NEJ";

	private static final List<String> COMPARED_INCOME_TYPES = List.of("SALARY", "OCCUPATIONAL_PENSION_INSURANCE", "CHILD_SUPPORT", "RENT_SHARE_FROM_CHILD");

	private static final String NORM_NATIONAL = "NATIONAL_NORM";
	private static final String NORM_OTHER = "OTHER_NORM";
	// FamilyCare carries the previous norm as free text; "Riksnorm …" is the national norm.
	private static final String NORM_NATIONAL_PREFIX = "riksnorm";

	private static final String LABEL_APPLICANT = "Sökande";

	private static final String PLACEHOLDER_PERSONAL_NUMBER = "PERSONNUMMER";
	private static final String PLACEHOLDER_NAME = "NAMN";
	private static final String PLACEHOLDER_WORK_EXTENT = "HELTID/DELTID";
	private static final String PLACEHOLDER_SICK_LEAVE_LEVEL = "HELTID 100%/DELTID 75%/50%/25%";
	private static final String PLACEHOLDER_SFI_STUDY_PATH = "1/2/3";
	private static final String PLACEHOLDER_SFI_COURSE = "A/B/C/D";
	private static final String PLACEHOLDER_OTHER_DESCRIPTION = "XX";
	private static final String PLACEHOLDER_COUNT = "ANTAL";
	private static final String PLACEHOLDER_NORM = "NORM";

	private static final String WORK_EXTENT_FULL = "FULL";
	private static final String LABEL_WORK_EXTENT_FULL = "heltid";
	private static final String LABEL_WORK_EXTENT_PART = "deltid";

	private static final String RULE_FALLBACK = "Kontrollera uppgiften i ansökan";

	private static final Logger LOG = LoggerFactory.getLogger(ApplicationRuleFeeder.class);

	private final ApplicationRulesService applicationRulesService;
	private final AttachmentService attachmentService;

	ApplicationRuleFeeder(final ApplicationRulesService applicationRulesService, final AttachmentService attachmentService) {
		this.applicationRulesService = applicationRulesService;
		this.attachmentService = attachmentService;
	}

	public List<WarningService.WarningInput> applicationQuestionWarnings(final String municipalityId, final String errandId,
		final FinancialAssistanceEntity errand) {

		final var warnings = new ArrayList<WarningService.WarningInput>();

		children(errand).forEach(child -> childResidenceWarning(municipalityId, child).ifPresent(warnings::add));
		yesNoWarning(municipalityId, QUESTION_CHILDREN_RESIDENCE_CHANGED, errand.getChildrenResidenceChanged(), "children-residence").ifPresent(warnings::add);
		yesNoWarning(municipalityId, QUESTION_HOUSING_CHANGED, errand.getHousingChanged(), "housing-situation").ifPresent(warnings::add);
		declaredIncomeTypes(errand).forEach(incomeType -> incomeTypeWarning(municipalityId, incomeType).ifPresent(warnings::add));
		yesNoWarning(municipalityId, QUESTION_PENDING_BENEFIT, errand.getHasPendingBenefits(), "pending-benefits").ifPresent(warnings::add);
		yesNoWarning(municipalityId, QUESTION_NEW_ASSETS, errand.getHasAssets(), "assets").ifPresent(warnings::add);
		plannings(errand).forEach(planning -> planningWarning(municipalityId, planning).ifPresent(warnings::add));
		persons(errand).forEach(person -> paymentMethodWarning(municipalityId, person).ifPresent(warnings::add));
		yesNoWarning(municipalityId, QUESTION_ATTACHMENTS, hasApplicationAttachments(errandId), "attachments").ifPresent(warnings::add);
		yesNoWarning(municipalityId, QUESTION_STAY_IN_MUNICIPALITY, errand.getStaysInMunicipality(), "stay-municipality").ifPresent(warnings::add);

		return List.copyOf(warnings);
	}

	public List<WarningService.WarningInput> incomeComparisonWarnings(final String municipalityId, final FinancialAssistanceEntity errand,
		final Map<String, BigDecimal> previousIncomeAmounts) {

		final var previous = ofNullable(previousIncomeAmounts).orElseGet(Map::of);

		return COMPARED_INCOME_TYPES.stream()
			.map(incomeType -> incomeComparisonWarning(municipalityId, errand, incomeType, previous.get(incomeType)))
			.flatMap(Optional::stream)
			.toList();
	}

	public List<WarningService.WarningInput> previousCalculationWarnings(final String municipalityId, final FinancialAssistanceEntity errand,
		final PreviousHousehold previous) {

		if ((previous == null) || (previous.memberCount() == 0)) {
			return List.of();
		}

		final var warnings = new ArrayList<WarningService.WarningInput>();
		childrenComparisonWarning(municipalityId, errand, previous).ifPresent(warnings::add);
		householdCountWarning(municipalityId, errand, previous).ifPresent(warnings::add);
		normWarning(municipalityId, errand, previous).ifPresent(warnings::add);
		return List.copyOf(warnings);
	}

	private Optional<WarningService.WarningInput> childResidenceWarning(final String municipalityId, final FaChild child) {
		if (!hasText(child.getResidenceExtent())) {
			return Optional.empty();
		}
		final var verdict = applicationRulesService.question(municipalityId, QUESTION_CHILD_RESIDENCE_EXTENT, child.getResidenceExtent());
		// The PERSONNUMMER placeholder gets the child's name: a personal number does not belong in a warning text.
		return toWarning(verdict, childSourceKey(child), replaceFirst(ruleText(verdict), PLACEHOLDER_PERSONAL_NUMBER, childLabel(child)));
	}

	private Optional<WarningService.WarningInput> yesNoWarning(final String municipalityId, final String question, final Boolean answer,
		final String sourceKey) {

		if (answer == null) {
			return Optional.empty();
		}
		final var verdict = applicationRulesService.question(municipalityId, question, yesNo(answer));
		return toWarning(verdict, sourceKey, ruleText(verdict));
	}

	private Optional<WarningService.WarningInput> incomeTypeWarning(final String municipalityId, final String incomeType) {
		final var verdict = applicationRulesService.question(municipalityId, QUESTION_INCOME_TYPE, incomeType);
		return toWarning(verdict, incomeType, ruleText(verdict));
	}

	private Optional<WarningService.WarningInput> planningWarning(final String municipalityId, final FaPlanning planning) {
		if (!hasText(planning.getPlanningType())) {
			return Optional.empty();
		}
		final var verdict = applicationRulesService.question(municipalityId, QUESTION_PLANNING, planning.getPlanningType());
		final var sourceKey = roleLabel(planning.getPerson()) + ":" + planning.getPlanningType();
		return toWarning(verdict, sourceKey, planningText(ruleText(verdict), planning));
	}

	private Optional<WarningService.WarningInput> paymentMethodWarning(final String municipalityId, final FaPerson person) {
		if (person.getPaymentSameAsPrevious() == null) {
			return Optional.empty();
		}
		final var verdict = applicationRulesService.question(municipalityId, QUESTION_PAYMENT_SAME_AS_PREVIOUS, yesNo(person.getPaymentSameAsPrevious()));
		return toWarning(verdict, roleLabel(person.getRole()), ruleText(verdict));
	}

	private static String planningText(final String rule, final FaPlanning planning) {
		var text = replaceFirst(rule, PLACEHOLDER_NAME, roleLabel(planning.getPerson()));
		text = replaceFirst(text, PLACEHOLDER_SICK_LEAVE_LEVEL, percent(planning.getSickLeaveLevel()));
		text = replaceFirst(text, PLACEHOLDER_WORK_EXTENT, workExtentLabel(planning.getWorkExtent()));
		text = replaceFirst(text, PLACEHOLDER_SFI_STUDY_PATH, planning.getSfiStudyPath());
		text = replaceFirst(text, PLACEHOLDER_SFI_COURSE, planning.getSfiCourse());
		return replaceFirst(text, PLACEHOLDER_OTHER_DESCRIPTION, planning.getOtherDescription());
	}

	// Tri-state on purpose: null (attachments unreadable) skips the question instead of answering "no".
	@SuppressWarnings("java:S2447")
	private Boolean hasApplicationAttachments(final String errandId) {
		try {
			return attachmentService.applicationAttachmentsExist(errandId);
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the errand's attachments — skipping the attachment rule", e);
			return null;
		}
	}

	private Optional<WarningService.WarningInput> incomeComparisonWarning(final String municipalityId, final FinancialAssistanceEntity errand,
		final String incomeType, final BigDecimal previousAmount) {

		final var applicationSum = declaredIncomeSum(errand, incomeType);
		// Not asked when neither side has the type: the table would read both sums as zero and find nothing.
		if ((previousAmount == null) && (applicationSum == null)) {
			return Optional.empty();
		}

		final var verdict = applicationRulesService.incomeAgainstPrevious(municipalityId, incomeType, previousAmount != null,
			applicationSum != null, previousAmount, applicationSum);
		return toWarning(verdict, incomeType, ruleText(verdict));
	}

	private static BigDecimal declaredIncomeSum(final FinancialAssistanceEntity errand, final String incomeType) {
		final var matching = incomes(errand).filter(income -> incomeType.equals(income.getIncomeType())).toList();
		if (matching.isEmpty()) {
			return null;
		}
		return matching.stream()
			.map(FaIncome::getAmount)
			.filter(Objects::nonNull)
			.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private Optional<WarningService.WarningInput> childrenComparisonWarning(final String municipalityId, final FinancialAssistanceEntity errand,
		final PreviousHousehold previous) {

		if (!TRUE.equals(errand.getHasChildrenUnder21())) {
			return Optional.empty();
		}

		// A household with a member that cannot be named would make every renewal look like a mismatch.
		if (!previous.partyIdsComplete()) {
			LOG.warn("The previous calculation's household came back incomplete — skipping the children comparison");
			return Optional.empty();
		}

		final var childIds = partyIdKeys(children(errand).map(FaChild::getPartyId).toList());
		final var adultIds = partyIdKeys(persons(errand).map(FaPerson::getPartyId).toList());
		if (childIds.isEmpty() || adultIds.isEmpty()) {
			LOG.warn("A household member on the errand carries no party id — skipping the children comparison");
			return Optional.empty();
		}

		final var previousChildIds = previous.partyIds().stream()
			.map(ApplicationRuleFeeder::partyIdKey)
			.filter(partyId -> !adultIds.get().contains(partyId))
			.collect(toCollection(LinkedHashSet::new));

		final var verdict = applicationRulesService.againstPreviousCalculation(municipalityId, COMPARISON_CHILDREN,
			childIds.get().equals(previousChildIds));
		return toWarning(verdict, "children", ruleText(verdict));
	}

	private Optional<WarningService.WarningInput> householdCountWarning(final String municipalityId, final FinancialAssistanceEntity errand,
		final PreviousHousehold previous) {

		final var declared = errand.getHousingPersonCount();
		if (TRUE.equals(errand.getHousingChanged()) || (declared == null)) {
			return Optional.empty();
		}

		final var verdict = applicationRulesService.againstPreviousCalculation(municipalityId, COMPARISON_HOUSEHOLD_COUNT,
			declared.intValue() == previous.memberCount());
		final var text = replaceFirst(replaceFirst(ruleText(verdict), PLACEHOLDER_COUNT, String.valueOf(declared)),
			PLACEHOLDER_COUNT, String.valueOf(previous.memberCount()));
		return toWarning(verdict, "household-count", text);
	}

	private Optional<WarningService.WarningInput> normWarning(final String municipalityId, final FinancialAssistanceEntity errand,
		final PreviousHousehold previous) {

		final var applicationNorm = applicationNorm(errand);
		final var previousNorm = previousNorm(previous.norm());
		if (applicationNorm.isEmpty() || previousNorm.isEmpty()) {
			return Optional.empty();
		}

		final var verdict = applicationRulesService.againstPreviousCalculation(municipalityId, COMPARISON_NORM,
			applicationNorm.get().equals(previousNorm.get()));
		final var text = replaceFirst(replaceFirst(ruleText(verdict), PLACEHOLDER_NORM, normLabel(applicationNorm.get())),
			PLACEHOLDER_NORM, previous.norm().trim());
		return toWarning(verdict, "norm", text);
	}

	private static Optional<String> applicationNorm(final FinancialAssistanceEntity errand) {
		final var normTypes = ofNullable(errand.getNormType()).orElseGet(List::of);
		if (normTypes.contains(NORM_NATIONAL)) {
			return Optional.of(NORM_NATIONAL);
		}
		if (normTypes.contains(NORM_OTHER)) {
			return Optional.of(NORM_OTHER);
		}
		return Optional.empty();
	}

	private static Optional<String> previousNorm(final String norm) {
		if (!hasText(norm)) {
			return Optional.empty();
		}
		if (norm.trim().toLowerCase().startsWith(NORM_NATIONAL_PREFIX)) {
			return Optional.of(NORM_NATIONAL);
		}
		return Optional.of(NORM_OTHER);
	}

	private static String normLabel(final String normType) {
		return ofNullable(normTypeDisplayName(normType)).orElseGet(() -> normTypeDisplayName(NORM_OTHER));
	}

	private static Optional<Set<String>> partyIdKeys(final List<String> partyIds) {
		if (partyIds.stream().anyMatch(partyId -> !hasText(partyId))) {
			return Optional.empty();
		}
		return Optional.of(partyIds.stream()
			.map(ApplicationRuleFeeder::partyIdKey)
			.collect(toCollection(LinkedHashSet::new)));
	}

	private static String partyIdKey(final String partyId) {
		return partyId.trim().toLowerCase(Locale.ROOT);
	}

	private static Optional<WarningService.WarningInput> toWarning(final ApplicationRulesService.RuleVerdict verdict,
		final String sourceKey, final String message) {

		if (!verdict.warning()) {
			return Optional.empty();
		}
		return Optional.of(new WarningService.WarningInput(warningType(verdict.code()), sourceKey, message));
	}

	private static String warningType(final String code) {
		return ofNullable(code).filter(StringUtils::hasText).orElse(WarningService.TYPE_APPLICATION_REVIEW);
	}

	private static String ruleText(final ApplicationRulesService.RuleVerdict verdict) {
		return ofNullable(verdict.rule()).filter(StringUtils::hasText).orElse(RULE_FALLBACK);
	}

	private static String replaceFirst(final String text, final String placeholder, final String value) {
		if (!hasText(value)) {
			return text;
		}
		final var index = text.indexOf(placeholder);
		if (index < 0) {
			return text;
		}
		return text.substring(0, index) + value + text.substring(index + placeholder.length());
	}

	private static String yesNo(final Boolean answer) {
		if (TRUE.equals(answer)) {
			return ANSWER_YES;
		}
		return ANSWER_NO;
	}

	private static String roleLabel(final String role) {
		return ofNullable(roleDisplayName(role)).orElse(LABEL_APPLICANT);
	}

	private static String workExtentLabel(final String workExtent) {
		if (!hasText(workExtent)) {
			return null;
		}
		if (WORK_EXTENT_FULL.equals(workExtent)) {
			return LABEL_WORK_EXTENT_FULL;
		}
		return LABEL_WORK_EXTENT_PART;
	}

	private static String percent(final String level) {
		if (!hasText(level)) {
			return null;
		}
		return level + "%";
	}

	private static String childLabel(final FaChild child) {
		final var name = Stream.of(child.getFirstName(), child.getLastName())
			.filter(StringUtils::hasText)
			.reduce((first, second) -> first + " " + second)
			.orElse(null);
		return ofNullable(name).filter(StringUtils::hasText).orElseGet(child::getPartyId);
	}

	private static String childSourceKey(final FaChild child) {
		return ofNullable(child.getPartyId()).filter(StringUtils::hasText).orElseGet(() -> childLabel(child));
	}

	private static Set<String> declaredIncomeTypes(final FinancialAssistanceEntity errand) {
		return incomes(errand)
			.map(FaIncome::getIncomeType)
			.filter(StringUtils::hasText)
			.collect(toCollection(LinkedHashSet::new));
	}

	private static Stream<FaIncome> incomes(final FinancialAssistanceEntity errand) {
		return ofNullable(errand.getIncomes()).orElseGet(List::of).stream().filter(Objects::nonNull);
	}

	private static Stream<FaChild> children(final FinancialAssistanceEntity errand) {
		return ofNullable(errand.getChildren()).orElseGet(List::of).stream().filter(Objects::nonNull);
	}

	private static Stream<FaPerson> persons(final FinancialAssistanceEntity errand) {
		return ofNullable(errand.getPersons()).orElseGet(List::of).stream().filter(Objects::nonNull);
	}

	private static Stream<FaPlanning> plannings(final FinancialAssistanceEntity errand) {
		return ofNullable(errand.getPlannings()).orElseGet(List::of).stream().filter(Objects::nonNull);
	}
}
