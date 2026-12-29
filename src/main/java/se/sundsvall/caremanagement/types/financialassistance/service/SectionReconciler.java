package se.sundsvall.caremanagement.types.financialassistance.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ObjIntConsumer;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FaNormExpenseRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FaNormIncomeRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FaNormPersonRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaNormExpenseEntity;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaNormIncomeEntity;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaNormPersonEntity;

import static java.util.Optional.ofNullable;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceLabels.costDisplayName;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceLabels.roleDisplayName;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.ORIGIN_APPLICATION;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.ORIGIN_SYSTEM;

@Component
class SectionReconciler {

	private final FaNormPersonRepository personRepository;
	private final FaNormIncomeRepository incomeRepository;
	private final FaNormExpenseRepository expenseRepository;

	SectionReconciler(final FaNormPersonRepository personRepository, final FaNormIncomeRepository incomeRepository, final FaNormExpenseRepository expenseRepository) {
		this.personRepository = personRepository;
		this.incomeRepository = incomeRepository;
		this.expenseRepository = expenseRepository;
	}

	private static final SectionOps<FaNormPersonEntity> PERSON_OPS = new SectionOps<>(SectionReconciler::personKey, FaNormPersonEntity::getOrigin,
		SectionReconciler::copyPersonProcess, SectionReconciler::personLabel);
	private static final SectionOps<FaNormIncomeEntity> INCOME_OPS = new SectionOps<>(SectionReconciler::incomeKey, FaNormIncomeEntity::getOrigin,
		SectionReconciler::copyIncomeProcess, SectionReconciler::incomeLabel);
	private static final SectionOps<FaNormExpenseEntity> EXPENSE_OPS = new SectionOps<>(SectionReconciler::expenseKey, FaNormExpenseEntity::getOrigin,
		SectionReconciler::copyExpenseProcess, SectionReconciler::expenseLabel);

	Diff reconcilePersons(final String errandId, final List<FaNormPersonEntity> fresh) {
		final var saver = positioningSaver(personRepository.nextPositionForErrand(errandId), FaNormPersonEntity::getPosition, FaNormPersonEntity::setPosition, personRepository::save);
		return merge(ORIGIN_SYSTEM, personRepository.findByErrandId(errandId), nullSafe(fresh), PERSON_OPS, saver);
	}

	Diff reconcileIncomes(final String errandId, final List<FaNormIncomeEntity> fresh) {
		final var saver = positioningSaver(incomeRepository.nextPositionForErrand(errandId), FaNormIncomeEntity::getPosition, FaNormIncomeEntity::setPosition, incomeRepository::save);
		final var existing = incomeRepository.findByErrandId(errandId);
		// SSBTEK rows and the application's incomes are merged apart, so neither refreshes the other; only the SSBTEK side
		// is reported, since the application's incomes are already in front of the caseworker.
		final var byApplication = nullSafe(fresh).stream().collect(Collectors.partitioningBy(row -> ORIGIN_APPLICATION.equals(row.getOrigin())));
		merge(ORIGIN_APPLICATION, existing, byApplication.get(true), INCOME_OPS, saver);
		return merge(ORIGIN_SYSTEM, existing, byApplication.get(false), INCOME_OPS, saver);
	}

	Diff reconcileExpenses(final String errandId, final List<FaNormExpenseEntity> fresh) {
		final var saver = positioningSaver(expenseRepository.nextPositionForErrand(errandId), FaNormExpenseEntity::getPosition, FaNormExpenseEntity::setPosition, expenseRepository::save);
		return merge(ORIGIN_SYSTEM, expenseRepository.findByErrandId(errandId), nullSafe(fresh), EXPENSE_OPS, saver);
	}

	private record SectionOps<E>(Function<E, String> keyOf, Function<E, String> originOf, BiConsumer<E, E> copyProcessInto, Function<E, String> labelOf) {}

	// A matching system row gets only its process columns refreshed, so the caseworker's values, notes and soft-deletes
	// survive. A row gone from the fresh set is reported, never deleted. Caseworker rows are never matched.
	private static <E> Diff merge(
		final String processOrigin,
		final List<E> existing,
		final List<E> fresh,
		final SectionOps<E> ops,
		final Consumer<E> persist) {

		final var systemByKey = new LinkedHashMap<String, E>();
		for (final var row : existing) {
			if (processOrigin.equals(ops.originOf().apply(row))) {
				systemByKey.putIfAbsent(ops.keyOf().apply(row), row);
			}
		}

		final var freshKeys = new LinkedHashSet<String>();
		final var added = new ArrayList<String>();
		for (final var freshRow : fresh) {
			final var key = ops.keyOf().apply(freshRow);
			freshKeys.add(key);
			final var match = systemByKey.get(key);
			if (match != null) {
				ops.copyProcessInto().accept(match, freshRow);
				persist.accept(match);
			} else {
				persist.accept(freshRow);
				added.add(ops.labelOf().apply(freshRow));
			}
		}

		final var dropped = systemByKey.entrySet().stream()
			.filter(entry -> !freshKeys.contains(entry.getKey()))
			.map(entry -> ops.labelOf().apply(entry.getValue()))
			.toList();

		return new Diff(added, dropped);
	}

	// A boxed Integer on purpose: a row without a position yet reports null.
	@SuppressWarnings("java:S4276")
	private static <E> Consumer<E> positioningSaver(final int start, final Function<E, Integer> getPosition, final ObjIntConsumer<E> setPosition, final Consumer<E> save) {
		final var next = new AtomicInteger(start);
		return entity -> {
			if (getPosition.apply(entity) == null) {
				setPosition.accept(entity, next.getAndIncrement());
			}
			save.accept(entity);
		};
	}

	private static <E> List<E> nullSafe(final List<E> list) {
		return ofNullable(list).orElseGet(List::of);
	}

	private static String incomeKey(final FaNormIncomeEntity e) {
		return String.valueOf(e.getTypeId());
	}

	private static String expenseKey(final FaNormExpenseEntity e) {
		return e.getCostType() + "|" + ofNullable(e.getOtherSubType()).orElse("") + "|" + ofNullable(e.getSpecification()).orElse("") + "|" + ofNullable(e.getBucket()).orElse("");
	}

	private static String personKey(final FaNormPersonEntity e) {
		// Children may carry no partyId; without the name they would all collapse onto one key.
		final var identity = ofNullable(e.getPartyId()).filter(StringUtils::hasText).orElseGet(e::getName);
		return identity + "|" + e.getRole();
	}

	private static void copyIncomeProcess(final FaNormIncomeEntity target, final FaNormIncomeEntity fresh) {
		target.setTypeName(fresh.getTypeName());
		target.setApplicantProcessAmount(fresh.getApplicantProcessAmount());
		target.setApplicantAmountDate(fresh.getApplicantAmountDate());
		target.setCoapplicantProcessAmount(fresh.getCoapplicantProcessAmount());
		target.setCoapplicantAmountDate(fresh.getCoapplicantAmountDate());
	}

	// Not appliedAmount: it is the citizen's figure, written once, and a caseworker may have corrected it.
	private static void copyExpenseProcess(final FaNormExpenseEntity target, final FaNormExpenseEntity fresh) {
		target.setProcessAmount(fresh.getProcessAmount());
		target.setBucket(fresh.getBucket());
	}

	private static void copyPersonProcess(final FaNormPersonEntity target, final FaNormPersonEntity fresh) {
		target.setName(fresh.getName());
		target.setProcessDays(fresh.getProcessDays());
		target.setAmount(fresh.getAmount());
	}

	private static String incomeLabel(final FaNormIncomeEntity e) {
		return ofNullable(e.getTypeName()).orElse("Income");
	}

	private static String expenseLabel(final FaNormExpenseEntity e) {
		return ofNullable(costDisplayName(e.getCostType())).orElse("Utgift") + ofNullable(e.getSpecification()).map(spec -> " – " + spec).orElse("");
	}

	// Never the party id: the label goes verbatim into a warning text.
	private static String personLabel(final FaNormPersonEntity e) {
		final var role = ofNullable(roleDisplayName(e.getRole())).orElse("Hushållsmedlem");
		if (!StringUtils.hasText(e.getName())) {
			return role;
		}
		return e.getName() + " (" + role + ")";
	}

	record Diff(List<String> added, List<String> dropped) {}
}
