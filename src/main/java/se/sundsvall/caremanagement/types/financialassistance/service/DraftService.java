package se.sundsvall.caremanagement.types.financialassistance.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CalculationDraft;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormExpenseInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormExpenseRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormHeaderInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormIncomeInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormIncomeRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormPersonInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormPersonRow;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FaCalculationDraftRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FaNormExpenseRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FaNormIncomeRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FaNormPersonRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaCalculationDraftEntity;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaNormExpenseEntity;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaNormIncomeEntity;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaNormPersonEntity;
import se.sundsvall.caremanagement.types.financialassistance.service.mapper.CalculationDraftMapper;
import se.sundsvall.caremanagement.types.financialassistance.service.model.DraftChanges;
import se.sundsvall.dept44.problem.Problem;

import static java.util.Optional.ofNullable;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.ORIGIN_APPLICATION;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.ORIGIN_CASEWORKER;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.ORIGIN_SYSTEM;

@Service
public class DraftService {

	private static final String NO_DRAFT_FOR_ERRAND = "No draft calculation for errand";

	private final FaCalculationDraftRepository calculationDraftRepository;
	private final FaNormIncomeRepository incomeRepository;
	private final FaNormExpenseRepository expenseRepository;
	private final FaNormPersonRepository personRepository;
	private final SectionReconciler sectionReconciler;

	static final String DUPLICATE_MESSAGE_PREFIX = "Möjlig dubbelföring: ";
	static final String DUPLICATE_MESSAGE_INFIX = " finns både";

	DraftService(final FaCalculationDraftRepository calculationDraftRepository, final FaNormIncomeRepository incomeRepository,
		final FaNormExpenseRepository expenseRepository, final FaNormPersonRepository personRepository, final SectionReconciler sectionReconciler) {
		this.calculationDraftRepository = calculationDraftRepository;
		this.incomeRepository = incomeRepository;
		this.expenseRepository = expenseRepository;
		this.personRepository = personRepository;
		this.sectionReconciler = sectionReconciler;
	}

	@Transactional
	public DraftChanges refresh(final String errandId, final String applicationMonth, final Integer normId, final List<String> normType,
		final List<FaNormPersonEntity> freshPersons, final List<FaNormIncomeEntity> freshIncomes, final List<FaNormExpenseEntity> freshExpenses) {

		final var firstBuild = !calculationDraftRepository.existsById(errandId);
		upsertHeader(errandId, applicationMonth, normId, normType);

		final var persons = sectionReconciler.reconcilePersons(errandId, freshPersons);
		final var incomes = sectionReconciler.reconcileIncomes(errandId, freshIncomes);
		final var expenses = sectionReconciler.reconcileExpenses(errandId, freshExpenses);

		// With no previous draft every row would read as new since the previous calculation.
		if (firstBuild) {
			return new DraftChanges(List.of(), List.of(), List.of(), List.of(), List.of(), List.of());
		}
		return new DraftChanges(incomes.added(), incomes.dropped(), expenses.added(), expenses.dropped(), persons.added(), persons.dropped());
	}

	@Transactional(readOnly = true)
	// Warns rather than merges: only the caseworker can tell whether the two rows are the same money.
	public List<WarningService.WarningInput> duplicateIncomeWarnings(final String errandId) {
		final var byType = incomeRepository.findByErrandId(errandId).stream()
			.filter(row -> !row.isDeleted())
			.filter(row -> row.getTypeId() != null)
			.collect(Collectors.groupingBy(FaNormIncomeEntity::getTypeId, LinkedHashMap::new, Collectors.toList()));

		return byType.values().stream()
			.filter(DraftService::hasBothOrigins)
			.map(rows -> {
				final var label = ofNullable(rows.getFirst().getTypeName()).filter(StringUtils::hasText).orElse("Inkomst");
				return new WarningService.WarningInput(WarningService.TYPE_INCOME_DUPLICATED,
					"income-duplicate:" + rows.getFirst().getTypeId(),
					DUPLICATE_MESSAGE_PREFIX + label + DUPLICATE_MESSAGE_INFIX + processSource(rows) + " och tillagd av handläggare "
						+ "— kontrollera att inkomsten inte räknas två gånger");
			})
			.toList();
	}

	private static boolean hasBothOrigins(final List<FaNormIncomeEntity> rows) {
		final var origins = rows.stream().map(FaNormIncomeEntity::getOrigin).collect(Collectors.toSet());
		return (origins.contains(ORIGIN_SYSTEM) || origins.contains(ORIGIN_APPLICATION)) && origins.contains(ORIGIN_CASEWORKER);
	}

	private static String processSource(final List<FaNormIncomeEntity> rows) {
		if (rows.stream().anyMatch(row -> ORIGIN_SYSTEM.equals(row.getOrigin()))) {
			return " från SSBTEK";
		}
		return " från ansökan";
	}

	private void upsertHeader(final String errandId, final String applicationMonth, final Integer normId, final List<String> normType) {
		final var header = calculationDraftRepository.findById(errandId).orElseGet(() -> FaCalculationDraftEntity.create().withErrandId(errandId));
		ofNullable(applicationMonth).filter(StringUtils::hasText).ifPresent(month -> {
			header.setApplicationMonth(month);
			final var parsed = YearMonth.parse(month);
			header.setCalculationFromDate(parsed.atDay(1));
			header.setCalculationToDate(parsed.atEndOfMonth());
		});
		// A norm the caseworker picked stands, or the daily run would put the process's choice back every night.
		if (!Boolean.TRUE.equals(header.getNormSetByCaseworker())) {
			ofNullable(normId).ifPresent(header::setNormId);
		}
		// A copy: handing on the errand entity's own collection makes Hibernate fail the flush (shared references).
		ofNullable(normType).filter(list -> !list.isEmpty()).ifPresent(list -> header.setNormType(new ArrayList<>(list)));
		header.setCalculationDate(LocalDate.now(ZoneId.systemDefault()));
		calculationDraftRepository.save(header);
	}

	@Transactional
	public CalculationDraft patchHeader(final String errandId, final NormHeaderInput input) {
		final var header = calculationDraftRepository.findById(errandId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, NO_DRAFT_FOR_ERRAND));
		ofNullable(input.getNormId()).ifPresent(normId -> header.withNormId(normId).setNormSetByCaseworker(true));
		ofNullable(input.getNormType()).filter(list -> !list.isEmpty()).ifPresent(header::setNormType);
		ofNullable(input.getCalculationFromDate()).ifPresent(header::setCalculationFromDate);
		ofNullable(input.getCalculationToDate()).ifPresent(header::setCalculationToDate);
		ofNullable(input.getCalculationDate()).ifPresent(header::setCalculationDate);
		ofNullable(input.getHasCustomHouseholdSize()).ifPresent(header::setHasCustomHouseholdSize);
		ofNullable(input.getHouseholdSize()).ifPresent(header::setHouseholdSize);
		calculationDraftRepository.save(header);
		return loadDraft(errandId);
	}

	@Transactional(readOnly = true)
	public CalculationDraft get(final String errandId) {
		return loadDraft(errandId);
	}

	private CalculationDraft loadDraft(final String errandId) {
		final var header = calculationDraftRepository.findById(errandId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, NO_DRAFT_FOR_ERRAND));
		return CalculationDraftMapper.toCalculationDraft(header,
			incomeRepository.findByErrandId(errandId), expenseRepository.findByErrandId(errandId), personRepository.findByErrandId(errandId));
	}

	@Transactional
	public NormIncomeRow addIncome(final String errandId, final NormIncomeInput input) {
		if ((input.getTypeId() == null) && !StringUtils.hasText(input.getTypeName())) {
			throw Problem.valueOf(BAD_REQUEST, "An income row needs a typeId or a typeName");
		}
		requireHeader(errandId);
		final var entity = incomeRepository.save(CalculationDraftMapper.toNewIncomeEntity(errandId, incomeRepository.nextPositionForErrand(errandId), input));
		return CalculationDraftMapper.toIncomeRow(entity);
	}

	@Transactional
	public NormIncomeRow patchIncome(final String errandId, final String rowId, final NormIncomeInput input) {
		final var entity = requireIncome(errandId, rowId);
		entity.setApplicantCaseworkerAmount(input.getApplicantCaseworkerAmount());
		entity.setCoapplicantCaseworkerAmount(input.getCoapplicantCaseworkerAmount());
		entity.setNote(input.getNote());
		return CalculationDraftMapper.toIncomeRow(incomeRepository.save(entity));
	}

	@Transactional
	public NormIncomeRow setIncomeDeleted(final String errandId, final String rowId, final boolean deleted) {
		final var entity = requireIncome(errandId, rowId);
		entity.setDeleted(deleted);
		return CalculationDraftMapper.toIncomeRow(incomeRepository.save(entity));
	}

	@Transactional
	public NormExpenseRow addExpense(final String errandId, final NormExpenseInput input) {
		requireHeader(errandId);
		final var entity = expenseRepository.save(CalculationDraftMapper.toNewExpenseEntity(errandId, expenseRepository.nextPositionForErrand(errandId), input));
		return CalculationDraftMapper.toExpenseRow(entity);
	}

	@Transactional
	public NormExpenseRow patchExpense(final String errandId, final String rowId, final NormExpenseInput input) {
		final var entity = requireExpense(errandId, rowId);
		// The citizen's applied amount is never restored by the daily refresh, so a patch without one must not erase it.
		ofNullable(input.getAppliedAmount()).ifPresent(entity::setAppliedAmount);
		entity.setCaseworkerAmount(input.getCaseworkerAmount());
		entity.setNote(input.getNote());
		return CalculationDraftMapper.toExpenseRow(expenseRepository.save(entity));
	}

	@Transactional
	public NormExpenseRow setExpenseDeleted(final String errandId, final String rowId, final boolean deleted) {
		final var entity = requireExpense(errandId, rowId);
		entity.setDeleted(deleted);
		return CalculationDraftMapper.toExpenseRow(expenseRepository.save(entity));
	}

	@Transactional
	public NormPersonRow addPerson(final String errandId, final NormPersonInput input) {
		requireHeader(errandId);
		final var entity = personRepository.save(CalculationDraftMapper.toNewPersonEntity(errandId, personRepository.nextPositionForErrand(errandId), input));
		return CalculationDraftMapper.toPersonRow(entity);
	}

	@Transactional
	public NormPersonRow patchPerson(final String errandId, final String rowId, final NormPersonInput input) {
		final var entity = requirePerson(errandId, rowId);
		entity.setCaseworkerDays(input.getCaseworkerDays());
		ofNullable(input.getIncluded()).ifPresent(entity::setIncluded);
		entity.setDeviationFromDate(input.getDeviationFromDate());
		entity.setDeviationToDate(input.getDeviationToDate());
		entity.setNormInterval(input.getNormInterval());
		entity.setNote(input.getNote());
		return CalculationDraftMapper.toPersonRow(personRepository.save(entity));
	}

	@Transactional
	public NormPersonRow setPersonDeleted(final String errandId, final String rowId, final boolean deleted) {
		final var entity = requirePerson(errandId, rowId);
		entity.setDeleted(deleted);
		return CalculationDraftMapper.toPersonRow(personRepository.save(entity));
	}

	@Transactional(readOnly = true)
	public Optional<FaCalculationDraftEntity> header(final String errandId) {
		return calculationDraftRepository.findById(errandId);
	}

	@Transactional(readOnly = true)
	public List<FaNormIncomeEntity> allIncomes(final String errandId) {
		return incomeRepository.findByErrandId(errandId);
	}

	@Transactional(readOnly = true)
	public List<FaNormIncomeEntity> liveIncomes(final String errandId) {
		return incomeRepository.findByErrandId(errandId).stream().filter(row -> !row.isDeleted()).toList();
	}

	@Transactional(readOnly = true)
	public List<FaNormExpenseEntity> liveExpenses(final String errandId) {
		return expenseRepository.findByErrandId(errandId).stream().filter(row -> !row.isDeleted()).toList();
	}

	@Transactional(readOnly = true)
	public List<FaNormPersonEntity> livePersons(final String errandId) {
		return personRepository.findByErrandId(errandId).stream().filter(row -> !row.isDeleted() && row.isIncluded()).toList();
	}

	private void requireHeader(final String errandId) {
		if (!calculationDraftRepository.existsById(errandId)) {
			throw Problem.valueOf(NOT_FOUND, NO_DRAFT_FOR_ERRAND);
		}
	}

	private FaNormIncomeEntity requireIncome(final String errandId, final String rowId) {
		return incomeRepository.findByIdAndErrandId(rowId, errandId).orElseThrow(() -> Problem.valueOf(NOT_FOUND, "No such income row on the errand's draft"));
	}

	private FaNormExpenseEntity requireExpense(final String errandId, final String rowId) {
		return expenseRepository.findByIdAndErrandId(rowId, errandId).orElseThrow(() -> Problem.valueOf(NOT_FOUND, "No such expense row on the errand's draft"));
	}

	private FaNormPersonEntity requirePerson(final String errandId, final String rowId) {
		return personRepository.findByIdAndErrandId(rowId, errandId).orElseThrow(() -> Problem.valueOf(NOT_FOUND, "No such person row on the errand's draft"));
	}
}
