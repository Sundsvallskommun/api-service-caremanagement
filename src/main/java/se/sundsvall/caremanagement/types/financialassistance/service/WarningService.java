package se.sundsvall.caremanagement.types.financialassistance.service;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationView;
import se.sundsvall.caremanagement.types.financialassistance.api.model.Warning;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FaWarningRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaWarningEntity;
import se.sundsvall.caremanagement.types.financialassistance.service.model.DraftChanges;
import se.sundsvall.dept44.problem.Problem;

import static java.time.ZoneOffset.UTC;
import static java.util.Comparator.comparing;
import static java.util.Comparator.naturalOrder;
import static java.util.Comparator.nullsLast;
import static java.util.Optional.ofNullable;
import static java.util.UUID.randomUUID;
import static java.util.stream.Collectors.toSet;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
public class WarningService {

	public static final String TYPE_UNHANDLED_INCOME = "UNHANDLED_INCOME";
	public static final String TYPE_INCOME_CHANGE = "INCOME_CHANGE";
	public static final String TYPE_MISSING_SSBTEK = "MISSING_SSBTEK";
	public static final String TYPE_NEW_INCOME = "NEW_INCOME";
	public static final String TYPE_NEW_EXPENSE = "NEW_EXPENSE";
	public static final String TYPE_NEW_PERSON = "NEW_PERSON";
	public static final String TYPE_INCOME_DROPPED = "INCOME_DROPPED";
	public static final String TYPE_HOUSEHOLD_CHANGE = "HOUSEHOLD_CHANGE";
	public static final String TYPE_HOUSING_COST_CHANGE = "HOUSING_COST_CHANGE";
	public static final String TYPE_EXPENSE_REVIEW = "EXPENSE_REVIEW";
	public static final String TYPE_INCOME_DUPLICATED = "INCOME_DUPLICATED";

	public static final String TYPE_CHILD_NOT_FULL_TIME = "CHILD_NOT_FULL_TIME";
	public static final String TYPE_CHILDREN_RESIDENCE_CHANGED = "CHILDREN_RESIDENCE_CHANGED";
	public static final String TYPE_HOUSING_SITUATION_CHANGED = "HOUSING_SITUATION_CHANGED";
	public static final String TYPE_SALARY_JOB_STIMULUS = "SALARY_JOB_STIMULUS";
	public static final String TYPE_PENDING_BENEFIT = "PENDING_BENEFIT";
	public static final String TYPE_NEW_ASSETS = "NEW_ASSETS";
	public static final String TYPE_PLANNING_REVIEW = "PLANNING_REVIEW";
	public static final String TYPE_PAYMENT_METHOD_CHANGED = "PAYMENT_METHOD_CHANGED";
	public static final String TYPE_ATTACHMENTS_PRESENT = "ATTACHMENTS_PRESENT";
	public static final String TYPE_STAY_OUTSIDE_MUNICIPALITY = "STAY_OUTSIDE_MUNICIPALITY";
	public static final String TYPE_APPLICATION_REVIEW = "APPLICATION_REVIEW";
	public static final String TYPE_INCOME_MISSING_VS_PREVIOUS_CALCULATION = "INCOME_MISSING_VS_PREVIOUS_CALCULATION";
	public static final String TYPE_INCOME_AMOUNT_MISMATCH_PREVIOUS_CALCULATION = "INCOME_AMOUNT_MISMATCH_PREVIOUS_CALCULATION";
	public static final String TYPE_CHILDREN_MISMATCH_PREVIOUS_CALCULATION = "CHILDREN_MISMATCH_PREVIOUS_CALCULATION";
	public static final String TYPE_HOUSEHOLD_COUNT_MISMATCH_PREVIOUS_CALCULATION = "HOUSEHOLD_COUNT_MISMATCH_PREVIOUS_CALCULATION";
	public static final String TYPE_NORM_MISMATCH_PREVIOUS_CALCULATION = "NORM_MISMATCH_PREVIOUS_CALCULATION";

	// No longer raised; kept for the stored warnings, which the calculation reconcile auto-closes.
	public static final String TYPE_INCOME_MISSING_PREVIOUS_PERIOD = "INCOME_MISSING_PREVIOUS_PERIOD";

	public static final String TYPE_INCOME_TRANSFERRED_LATE = "INCOME_TRANSFERRED_LATE";

	public static final String TYPE_INCOME_NOT_TRANSFERABLE = "INCOME_NOT_TRANSFERABLE";

	public static final String TYPE_SSBTEK_DAY_CHECK = "SSBTEK_DAY_CHECK";
	// No longer raised; kept for the stored warnings, which the calculation reconcile auto-closes.
	public static final String TYPE_PARENTAL_BENEFIT_PERIOD_CHECK = "PARENTAL_BENEFIT_PERIOD_CHECK";

	public static final String TYPE_FAMILY_DIFFERS_FROM_APPLICATION = "FAMILY_DIFFERS_FROM_APPLICATION";
	public static final String TYPE_FAMILY_DEVIATING_PERIOD = "FAMILY_DEVIATING_PERIOD";
	public static final String TYPE_COMMON_HOUSEHOLD_COST_CHECK = "COMMON_HOUSEHOLD_COST_CHECK";
	public static final String TYPE_PREVIOUS_NORM_NOT_AVAILABLE = "PREVIOUS_NORM_NOT_AVAILABLE";

	public static final String TYPE_PREVIOUS_DECISION_ADVANCE_ON_BENEFIT = "PREVIOUS_DECISION_ADVANCE_ON_BENEFIT";
	public static final String TYPE_EXPENSE_PARTIALLY_REJECTED = "EXPENSE_PARTIALLY_REJECTED";
	public static final String TYPE_CO_APPLICANT_SPLIT_PAYMENT = "CO_APPLICANT_SPLIT_PAYMENT";
	public static final String TYPE_RECOVERY_CLAIM = "RECOVERY_CLAIM";

	public static final String TYPE_SSBTEK_READ_FAILED = "SSBTEK_READ_FAILED";

	// Without it a failed read would auto-close the warnings that depend on it, and a closed warning is never re-opened.
	public static final String TYPE_LIFECARE_READ_FAILED = "LIFECARE_READ_FAILED";

	public static final String TYPE_SSBTEK_CALCULATION_DIFF = "SSBTEK_CALCULATION_DIFF";

	public static final String TYPE_PROCESS_RULE = "PROCESS_RULE";

	public static final String SOURCE_KEY_LIFECARE_RECOVERY_CLAIMS = "lifecare-read:recovery-claims";
	public static final String SOURCE_KEY_LIFECARE_PREVIOUS_DECISION = "lifecare-read:previous-decision";
	public static final String SOURCE_KEY_LIFECARE_PREVIOUS_FAMILY = "lifecare-read:previous-family";

	private static final Map<String, String> LIFECARE_READ_FAILED_MESSAGES = Map.of(
		SOURCE_KEY_LIFECARE_RECOVERY_CLAIMS, "Återkrav i Lifecare kunde inte läsas – eventuella återkrav visas inte, kontrollera dem i Lifecare. Nytt försök görs vid nästa uppdatering",
		SOURCE_KEY_LIFECARE_PREVIOUS_DECISION, "Föregående beslut i Lifecare kunde inte läsas – beslutsförslaget saknar föregående beslut, kontrollera det i Lifecare. Nytt försök görs vid nästa uppdatering",
		SOURCE_KEY_LIFECARE_PREVIOUS_FAMILY,
		"Familjen i föregående normberäkning kunde inte läsas från Lifecare – hushållet är taget från ansökan och familjevarningarna är inte kontrollerade, kontrollera mot Lifecare. Nytt försök görs vid nästa uppdatering");

	static final String MESSAGE_SSBTEK_READ_FAILED_PREFIX = "Fel att läsa SSBTEK ";
	static final String MESSAGE_SSBTEK_READ_FAILED_SUFFIX = ", nytt försök görs snart igen och ärendet kommer uppdateras med ny information";

	// Swedish wall-clock time in the text: the containers run on UTC.
	private static final ZoneId SSBTEK_READ_FAILED_ZONE = ZoneId.of("Europe/Stockholm");
	private static final DateTimeFormatter SSBTEK_READ_FAILED_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	public static String ssbtekReadFailureMessage(final OffsetDateTime failedAt) {
		return MESSAGE_SSBTEK_READ_FAILED_PREFIX
			+ SSBTEK_READ_FAILED_TIME.format(failedAt.atZoneSameInstant(SSBTEK_READ_FAILED_ZONE))
			+ MESSAGE_SSBTEK_READ_FAILED_SUFFIX;
	}

	private static final String SOURCE_KEY_SSBTEK = "SSBTEK";
	private static final int SOURCE_KEY_MAX_LENGTH = 255;

	public static final Set<String> DECISION_PROPOSAL_TYPES = Set.of(TYPE_PREVIOUS_DECISION_ADVANCE_ON_BENEFIT, TYPE_EXPENSE_PARTIALLY_REJECTED, TYPE_RECOVERY_CLAIM);
	public static final Set<String> PAYMENT_PROPOSAL_TYPES = Set.of(TYPE_CO_APPLICANT_SPLIT_PAYMENT);
	public static final Set<String> SSBTEK_READ_FAILURE_TYPES = Set.of(TYPE_SSBTEK_READ_FAILED);
	public static final Set<String> LIFECARE_READ_FAILURE_TYPES = Set.of(TYPE_LIFECARE_READ_FAILED);
	public static final Set<String> CALCULATION_SYNC_TYPES = Set.of(TYPE_SSBTEK_CALCULATION_DIFF);
	public static final Set<String> PREVIOUS_DECISION_TYPES = Set.of(TYPE_PREVIOUS_DECISION_ADVANCE_ON_BENEFIT);
	public static final Set<String> RECOVERY_CLAIM_TYPES = Set.of(TYPE_RECOVERY_CLAIM);
	public static final Set<String> PREVIOUS_FAMILY_TYPES = Set.of(TYPE_FAMILY_DIFFERS_FROM_APPLICATION, TYPE_FAMILY_DEVIATING_PERIOD, TYPE_COMMON_HOUSEHOLD_COST_CHECK);
	public static final Set<String> DRAFT_REFRESH_TYPES = Set.of(TYPE_NEW_INCOME, TYPE_NEW_EXPENSE, TYPE_NEW_PERSON, TYPE_INCOME_DROPPED,
		TYPE_EXPENSE_REVIEW, TYPE_INCOME_DUPLICATED, TYPE_INCOME_TRANSFERRED_LATE, TYPE_INCOME_NOT_TRANSFERABLE,
		TYPE_FAMILY_DIFFERS_FROM_APPLICATION, TYPE_FAMILY_DEVIATING_PERIOD, TYPE_COMMON_HOUSEHOLD_COST_CHECK, TYPE_PREVIOUS_NORM_NOT_AVAILABLE,
		TYPE_HOUSING_COST_CHANGE);

	public static final String SECTION_CALCULATION = "CALCULATION";
	public static final String SECTION_DECISION = "DECISION";
	public static final String SECTION_PAYMENT = "PAYMENT";

	private static final Map<String, String> LIFECARE_READ_FAILED_SECTIONS = Map.of(
		SOURCE_KEY_LIFECARE_RECOVERY_CLAIMS, SECTION_DECISION,
		SOURCE_KEY_LIFECARE_PREVIOUS_DECISION, SECTION_DECISION,
		SOURCE_KEY_LIFECARE_PREVIOUS_FAMILY, SECTION_CALCULATION);

	public static final String STATUS_OPEN = "OPEN";
	public static final String STATUS_ACKNOWLEDGED = "ACKNOWLEDGED";
	public static final String STATUS_CLOSED = "CLOSED";

	private static final Map<String, String> TYPE_DISPLAY_NAME = Map.ofEntries(
		Map.entry(TYPE_UNHANDLED_INCOME, "Ej hanterad inkomst"),
		Map.entry(TYPE_INCOME_CHANGE, "Inkomständring"),
		Map.entry(TYPE_MISSING_SSBTEK, "Saknas i SSBTEK"),
		Map.entry(TYPE_NEW_INCOME, "Ny inkomst"),
		Map.entry(TYPE_NEW_EXPENSE, "Ny utgift"),
		Map.entry(TYPE_NEW_PERSON, "Ny hushållsmedlem"),
		Map.entry(TYPE_INCOME_DROPPED, "Inkomst borttagen"),
		Map.entry(TYPE_HOUSEHOLD_CHANGE, "Förändrat hushåll"),
		Map.entry(TYPE_HOUSING_COST_CHANGE, "Förändrad boendekostnad"),
		Map.entry(TYPE_EXPENSE_REVIEW, "Manuell skälighetsbedömning"),
		Map.entry(TYPE_INCOME_DUPLICATED, "Möjlig dubbelförd inkomst"),
		Map.entry(TYPE_CHILD_NOT_FULL_TIME, "Barn bor inte heltid"),
		Map.entry(TYPE_CHILDREN_RESIDENCE_CHANGED, "Barns boende ändrat"),
		Map.entry(TYPE_HOUSING_SITUATION_CHANGED, "Boendesituation ändrad"),
		Map.entry(TYPE_SALARY_JOB_STIMULUS, "Lön – jobbstimulans"),
		Map.entry(TYPE_PENDING_BENEFIT, "Väntar på annan ersättning"),
		Map.entry(TYPE_NEW_ASSETS, "Nya tillgångar"),
		Map.entry(TYPE_PLANNING_REVIEW, "Kontrollera planering"),
		Map.entry(TYPE_PAYMENT_METHOD_CHANGED, "Nytt utbetalningssätt"),
		Map.entry(TYPE_ATTACHMENTS_PRESENT, "Bilagor att kontrollera"),
		Map.entry(TYPE_STAY_OUTSIDE_MUNICIPALITY, "Vistelse utanför kommunen"),
		Map.entry(TYPE_APPLICATION_REVIEW, "Kontrollera ansökan"),
		Map.entry(TYPE_INCOME_MISSING_VS_PREVIOUS_CALCULATION, "Inkomst saknas mot föregående beräkning"),
		Map.entry(TYPE_INCOME_AMOUNT_MISMATCH_PREVIOUS_CALCULATION, "Inkomstbelopp skiljer mot föregående beräkning"),
		Map.entry(TYPE_CHILDREN_MISMATCH_PREVIOUS_CALCULATION, "Barn stämmer inte mot föregående beräkning"),
		Map.entry(TYPE_HOUSEHOLD_COUNT_MISMATCH_PREVIOUS_CALCULATION, "Antal i bostaden stämmer inte mot föregående beräkning"),
		Map.entry(TYPE_SSBTEK_DAY_CHECK, "Kontrollera antal dagar"),
		Map.entry(TYPE_PARENTAL_BENEFIT_PERIOD_CHECK, "Kontrollera föräldrapenningperiod"),
		Map.entry(TYPE_NORM_MISMATCH_PREVIOUS_CALCULATION, "Norm stämmer inte mot föregående beräkning"),
		Map.entry(TYPE_PREVIOUS_DECISION_ADVANCE_ON_BENEFIT, "Föregående beslut var förskott på förmån"),
		Map.entry(TYPE_EXPENSE_PARTIALLY_REJECTED, "Utgift delvis ej godkänd – delavslag"),
		Map.entry(TYPE_CO_APPLICANT_SPLIT_PAYMENT, "Medsökande – kontrollera delad utbetalning"),
		Map.entry(TYPE_SSBTEK_READ_FAILED, "SSBTEK kunde inte läsas"),
		Map.entry(TYPE_LIFECARE_READ_FAILED, "Lifecare kunde inte läsas"),
		Map.entry(TYPE_INCOME_MISSING_PREVIOUS_PERIOD, "Inkomst saknas mot föregående SSBTEK-period"),
		Map.entry(TYPE_INCOME_TRANSFERRED_LATE, "Inkomst överförd i efterhand"),
		Map.entry(TYPE_INCOME_NOT_TRANSFERABLE, "Inkomst kunde inte föras över"),
		Map.entry(TYPE_FAMILY_DIFFERS_FROM_APPLICATION, "Familjen skiljer mot ansökan"),
		Map.entry(TYPE_FAMILY_DEVIATING_PERIOD, "Kontrollera omfattning"),
		Map.entry(TYPE_COMMON_HOUSEHOLD_COST_CHECK, "Kontrollera gemensamma hushållskostnader"),
		Map.entry(TYPE_PREVIOUS_NORM_NOT_AVAILABLE, "Föregående norm saknas för månaden"),
		Map.entry(TYPE_RECOVERY_CLAIM, "Återkrav i Lifecare"),
		Map.entry(TYPE_PROCESS_RULE, "Regel i processen"),
		Map.entry(TYPE_SSBTEK_CALCULATION_DIFF, "SSBTEK skiljer sig från normberäkningen"));

	private static final Map<String, String> STATUS_DISPLAY_NAME = Map.ofEntries(
		Map.entry(STATUS_OPEN, "Öppen"),
		Map.entry(STATUS_ACKNOWLEDGED, "Kvitterad"),
		Map.entry(STATUS_CLOSED, "Stängd"));

	private final FaWarningRepository warningRepository;

	WarningService(final FaWarningRepository warningRepository) {
		this.warningRepository = warningRepository;
	}

	public record WarningInput(String type, String sourceKey, String message) {
	}

	@Transactional
	public void reconcileCalculationWarnings(final String errandId, final List<String> unhandled, final List<String> changes,
		final List<String> missing, final DraftChanges draftChanges, final List<WarningInput> sectionWarnings) {
		doReconcileCalculationWarnings(errandId, unhandled, changes, missing, draftChanges, sectionWarnings, Set.of());
	}

	@Transactional
	public void reconcileCalculationWarnings(final String errandId, final List<String> unhandled, final List<String> changes,
		final List<String> missing, final DraftChanges draftChanges, final List<WarningInput> sectionWarnings, final Set<String> unverifiedTypes) {
		doReconcileCalculationWarnings(errandId, unhandled, changes, missing, draftChanges, sectionWarnings, unverifiedTypes);
	}

	private void doReconcileCalculationWarnings(final String errandId, final List<String> unhandled, final List<String> changes,
		final List<String> missing, final DraftChanges draftChanges, final List<WarningInput> sectionWarnings, final Set<String> unverifiedTypes) {

		final var unverified = ofNullable(unverifiedTypes).orElseGet(Set::of);
		final var inputs = ssbtekIncomeWarnings(unhandled, changes, missing);

		if (draftChanges != null) {
			ofList(draftChanges.addedIncomes()).forEach(text -> inputs.add(new WarningInput(TYPE_NEW_INCOME, sourceKey(text), "Ny inkomst i SSBTEK, ej införd i beräkningen: " + text)));
			ofList(draftChanges.addedExpenses()).forEach(text -> inputs.add(new WarningInput(TYPE_NEW_EXPENSE, sourceKey(text), "Ny utgift i ansökan: " + text)));
			ofList(draftChanges.addedPersons()).forEach(text -> inputs.add(new WarningInput(TYPE_NEW_PERSON, sourceKey(text), "Ny hushållsmedlem: " + text)));
			ofList(draftChanges.droppedIncomes()).forEach(text -> inputs.add(new WarningInput(TYPE_INCOME_DROPPED, sourceKey(text), "Inkomst inte längre i SSBTEK: " + text)));
		}

		ofNullable(sectionWarnings).ifPresent(inputs::addAll);
		inputs.stream()
			.filter(input -> unverified.contains(input.type()))
			.findFirst()
			.ifPresent(input -> {
				throw new IllegalArgumentException("warning type " + input.type() + " is unverified on this run");
			});
		reconcile(errandId, inputs, type -> !isSeparatelyReconciled(type) && !unverified.contains(type));
	}

	@Transactional
	public void reconcileRuleWarnings(final String errandId, final List<String> unhandled, final List<String> changes,
		final List<String> missing, final List<WarningInput> ruleWarnings) {
		doReconcileRuleWarnings(errandId, unhandled, changes, missing, ruleWarnings, Set.of());
	}

	@Transactional
	public void reconcileRuleWarnings(final String errandId, final List<String> unhandled, final List<String> changes,
		final List<String> missing, final List<WarningInput> ruleWarnings, final Set<String> unverifiedTypes) {
		doReconcileRuleWarnings(errandId, unhandled, changes, missing, ruleWarnings, unverifiedTypes);
	}

	private void doReconcileRuleWarnings(final String errandId, final List<String> unhandled, final List<String> changes,
		final List<String> missing, final List<WarningInput> ruleWarnings, final Set<String> unverifiedTypes) {

		final var unverified = ofNullable(unverifiedTypes).orElseGet(Set::of);
		final var rules = ofNullable(ruleWarnings).orElseGet(List::of);
		rules.stream()
			.filter(input -> DRAFT_REFRESH_TYPES.contains(input.type()))
			.findFirst()
			.ifPresent(input -> {
				throw new IllegalArgumentException("warning type " + input.type() + " belongs to the draft refresh");
			});

		final var inputs = ssbtekIncomeWarnings(unhandled, changes, missing);
		inputs.addAll(rules);
		inputs.stream()
			.filter(input -> unverified.contains(input.type()))
			.findFirst()
			.ifPresent(input -> {
				throw new IllegalArgumentException("warning type " + input.type() + " is unverified on this run");
			});
		reconcile(errandId, inputs, type -> !isSeparatelyReconciled(type) && !DRAFT_REFRESH_TYPES.contains(type) && !unverified.contains(type));
	}

	@Transactional
	public void closeResolvedDraftWarnings(final String errandId, final CalculationView calculation) {
		warningRepository.findByErrandId(errandId).stream()
			.filter(entity -> DRAFT_REFRESH_TYPES.contains(entity.getType()))
			.filter(entity -> !STATUS_CLOSED.equals(entity.getStatus()))
			.filter(entity -> SavedCalculationWarnings.resolved(entity, calculation))
			.forEach(entity -> warningRepository.save(entity.withStatus(STATUS_CLOSED).withAutoResolved(true)));
	}

	private static List<WarningInput> ssbtekIncomeWarnings(final List<String> unhandled, final List<String> changes, final List<String> missing) {
		final List<WarningInput> inputs = new ArrayList<>();
		ofList(unhandled).forEach(text -> inputs.add(new WarningInput(TYPE_UNHANDLED_INCOME, sourceKey(text), text)));
		ofList(changes).forEach(text -> inputs.add(new WarningInput(TYPE_INCOME_CHANGE, sourceKey(text), text)));
		ofList(missing).forEach(text -> inputs.add(new WarningInput(TYPE_MISSING_SSBTEK, text, "Saknas fortfarande i SSBTEK: " + text)));
		return inputs;
	}

	@Transactional
	public List<Warning> reconcileByTypes(final String errandId, final Set<String> ownedTypes, final List<WarningInput> current) {
		return doReconcileByTypes(errandId, ownedTypes, Set.of(), current);
	}

	@Transactional
	public List<Warning> reconcileByTypes(final String errandId, final Set<String> ownedTypes, final Set<String> unverifiedTypes, final List<WarningInput> current) {
		return doReconcileByTypes(errandId, ownedTypes, unverifiedTypes, current);
	}

	private List<Warning> doReconcileByTypes(final String errandId, final Set<String> ownedTypes, final Set<String> unverifiedTypes, final List<WarningInput> current) {
		final var unverified = ofNullable(unverifiedTypes).orElseGet(Set::of);
		current.stream()
			.filter(input -> !ownedTypes.contains(input.type()) || unverified.contains(input.type()))
			.findFirst()
			.ifPresent(input -> {
				throw new IllegalArgumentException("warning type " + input.type() + " is not owned by this reconcile");
			});
		reconcile(errandId, current, type -> ownedTypes.contains(type) && !unverified.contains(type));
		return warningRepository.findByErrandId(errandId).stream()
			.filter(entity -> ownedTypes.contains(entity.getType()))
			.sorted(comparing(FaWarningEntity::getCreated, nullsLast(naturalOrder())))
			.map(WarningService::toWarning)
			.toList();
	}

	@Transactional
	// Reconciled on its own: it is raised on runs without a calculation reconcile, which would close it on the next one.
	public void reconcileSsbtekReadFailure(final String errandId, final boolean readFailed) {
		final List<WarningInput> current;
		if (readFailed) {
			current = List.of(new WarningInput(TYPE_SSBTEK_READ_FAILED, SOURCE_KEY_SSBTEK, ssbtekReadFailureMessage(OffsetDateTime.now(SSBTEK_READ_FAILED_ZONE))));
		} else {
			current = List.of();
		}
		reconcile(errandId, current, SSBTEK_READ_FAILURE_TYPES::contains);
	}

	@Transactional
	public List<Warning> reconcileLifecareReadFailure(final String errandId, final String sourceKey, final boolean readFailed) {
		final var message = ofNullable(LIFECARE_READ_FAILED_MESSAGES.get(sourceKey))
			.orElseThrow(() -> new IllegalArgumentException("unknown Lifecare read " + sourceKey));
		final List<WarningInput> current;
		if (readFailed) {
			current = List.of(new WarningInput(TYPE_LIFECARE_READ_FAILED, sourceKey, message));
		} else {
			current = List.of();
		}
		final Predicate<FaWarningEntity> owned = entity -> TYPE_LIFECARE_READ_FAILED.equals(entity.getType()) && sourceKey.equals(entity.getSourceKey());
		reconcileEntities(errandId, current, owned);
		return warningRepository.findByErrandId(errandId).stream()
			.filter(owned)
			.sorted(comparing(FaWarningEntity::getCreated, nullsLast(naturalOrder())))
			.map(WarningService::toWarning)
			.toList();
	}

	private static boolean isSeparatelyReconciled(final String type) {
		return DECISION_PROPOSAL_TYPES.contains(type) || PAYMENT_PROPOSAL_TYPES.contains(type) || SSBTEK_READ_FAILURE_TYPES.contains(type)
			|| LIFECARE_READ_FAILURE_TYPES.contains(type) || CALCULATION_SYNC_TYPES.contains(type);
	}

	static String sectionOf(final String type, final String sourceKey) {
		if (TYPE_LIFECARE_READ_FAILED.equals(type)) {
			return ofNullable(sourceKey).map(LIFECARE_READ_FAILED_SECTIONS::get).orElse(SECTION_CALCULATION);
		}
		return sectionOf(type);
	}

	static String sectionOf(final String type) {
		if (DECISION_PROPOSAL_TYPES.contains(type)) {
			return SECTION_DECISION;
		}
		if (PAYMENT_PROPOSAL_TYPES.contains(type)) {
			return SECTION_PAYMENT;
		}
		return SECTION_CALCULATION;
	}

	void reconcile(final String errandId, final List<WarningInput> current, final Predicate<String> owned) {
		reconcileEntities(errandId, current, entity -> owned.test(entity.getType()));
	}

	private void reconcileEntities(final String errandId, final List<WarningInput> current, final Predicate<FaWarningEntity> owned) {
		final var existing = warningRepository.findByErrandId(errandId).stream()
			.filter(owned)
			.toList();
		final var currentKeys = current.stream().map(input -> key(input.type(), input.sourceKey())).collect(toSet());

		for (final var input : current) {
			final var match = existing.stream()
				.filter(entity -> key(entity.getType(), entity.getSourceKey()).equals(key(input.type(), input.sourceKey())))
				.findFirst();
			if (match.isEmpty()) {
				// INSERT IGNORE: a concurrent reconcile of the same errand may already have raised it.
				warningRepository.insertIgnore(randomUUID().toString(), errandId, input.type(), input.sourceKey(), input.message(), STATUS_OPEN, utcNow());
			} else if (!STATUS_CLOSED.equals(match.get().getStatus())) {
				warningRepository.save(match.get().withMessage(input.message()));
			}
		}

		existing.stream()
			.filter(entity -> !currentKeys.contains(key(entity.getType(), entity.getSourceKey())))
			.filter(entity -> !STATUS_CLOSED.equals(entity.getStatus()))
			.forEach(entity -> warningRepository.save(entity.withStatus(STATUS_CLOSED).withAutoResolved(true)));
	}

	@Transactional(readOnly = true)
	public List<Warning> list(final String errandId) {
		return warningRepository.findByErrandId(errandId).stream()
			.sorted(comparing(FaWarningEntity::getCreated, nullsLast(naturalOrder())))
			.map(WarningService::toWarning)
			.toList();
	}

	@Transactional(readOnly = true)
	public long countActive(final String errandId) {
		return warningRepository.countByErrandIdAndStatusNot(errandId, STATUS_CLOSED);
	}

	@Transactional
	public Warning create(final String errandId, final String type, final String sourceKey, final String message) {
		final var resolvedSourceKey = ofNullable(sourceKey).filter(StringUtils::hasText).orElseGet(() -> sourceKey(message));
		return warningRepository.findByErrandId(errandId).stream()
			.filter(entity -> key(entity.getType(), entity.getSourceKey()).equals(key(type, resolvedSourceKey)))
			.findFirst()
			.map(WarningService::toWarning)
			.orElseGet(() -> toWarning(warningRepository.save(FaWarningEntity.create()
				.withErrandId(errandId)
				.withType(type)
				.withSourceKey(resolvedSourceKey)
				.withMessage(message)
				.withStatus(STATUS_OPEN)
				.withAutoResolved(false))));
	}

	@Transactional
	public Warning updateStatus(final String errandId, final String warningId, final String status) {
		final var target = validateTargetStatus(status);
		final var entity = warningRepository.findByIdAndErrandId(warningId, errandId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, "Warning not found on errand"));
		return toWarning(warningRepository.save(entity.withStatus(target).withAutoResolved(false)));
	}

	private static String validateTargetStatus(final String status) {
		if (!STATUS_OPEN.equals(status) && !STATUS_ACKNOWLEDGED.equals(status) && !STATUS_CLOSED.equals(status)) {
			throw Problem.valueOf(BAD_REQUEST, "status must be OPEN, ACKNOWLEDGED or CLOSED");
		}
		return status;
	}

	public static List<WarningInput> toProcessRuleWarnings(final List<String> texts) {
		return ofList(texts).stream()
			.filter(StringUtils::hasText)
			.map(text -> new WarningInput(TYPE_PROCESS_RULE, text.substring(0, Math.min(text.length(), SOURCE_KEY_MAX_LENGTH)), text))
			.toList();
	}

	static String sourceKey(final String text) {
		if (text == null) {
			return "";
		}
		return text.split("[(:]", 2)[0].trim();
	}

	// UTC, matching how the entity stores timestamps (NORMALIZE), for the native insert.
	private static LocalDateTime utcNow() {
		return OffsetDateTime.now(ZoneId.systemDefault()).withOffsetSameInstant(UTC).toLocalDateTime();
	}

	private static String key(final String type, final String sourceKey) {
		return type + "::" + ofNullable(sourceKey).orElse("");
	}

	private static List<String> ofList(final List<String> list) {
		return ofNullable(list).orElseGet(List::of);
	}

	private static Warning toWarning(final FaWarningEntity entity) {
		return Warning.create()
			.withId(entity.getId())
			.withType(entity.getType())
			.withTypeDisplayName(TYPE_DISPLAY_NAME.get(entity.getType()))
			.withSection(sectionOf(entity.getType(), entity.getSourceKey()))
			.withSourceKey(entity.getSourceKey())
			.withMessage(entity.getMessage())
			.withStatus(entity.getStatus())
			.withStatusDisplayName(STATUS_DISPLAY_NAME.get(entity.getStatus()))
			.withAutoResolved(entity.isAutoResolved())
			.withCreated(entity.getCreated())
			.withUpdated(entity.getUpdated());
	}
}
