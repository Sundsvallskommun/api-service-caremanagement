package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation;

import generated.se.sundsvall.lifecareintegrator.CreateNormCalculationRequest;
import generated.se.sundsvall.lifecareintegrator.NormCalculationCatalogueEntry;
import generated.se.sundsvall.lifecareintegrator.NormCalculationChange;
import generated.se.sundsvall.lifecareintegrator.NormCalculationExpenseChange;
import generated.se.sundsvall.lifecareintegrator.NormCalculationExpenseRequest;
import generated.se.sundsvall.lifecareintegrator.NormCalculationHeaderChange;
import generated.se.sundsvall.lifecareintegrator.NormCalculationIncomeChange;
import generated.se.sundsvall.lifecareintegrator.NormCalculationIncomeRequest;
import generated.se.sundsvall.lifecareintegrator.NormCalculationMemberChange;
import generated.se.sundsvall.lifecareintegrator.NormCalculationMemberRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CalculationDraft;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormExpenseRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormHeaderInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormIncomeRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormPersonRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningRowInput;
import se.sundsvall.dept44.problem.Problem;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormberakningMapper.BUCKET_SPECIAL_EXPENSE;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormberakningMapper.ROLE_APPLICANT;

/**
 * The normberäkning as lifecare-integrator takes it: careM's draft as a new beräkning, and the tab's changes to a saved
 * one. lifecare-integrator places the members, counts the amounts and checks the rest against Lifecare.
 */
final class NormCalculationRequestMapper {

	private static final String ADD = "add";
	private static final String CHANGE = "change";
	private static final String REMOVE = "remove";
	private static final ZoneId SWEDEN = ZoneId.of("Europe/Stockholm");

	private NormCalculationRequestMapper() {}

	/**
	 * careM's draft as a new beräkning, not saved as final. A person without a partyId, a removed row and a row without
	 * an amount are left out.
	 *
	 * @param  draft       the draft
	 * @param  normName    the norm's name in Lifecare's catalogue, null for Lifecare's proposed norm
	 * @param  incomeTypes Lifecare's income types, naming an income whose own name is not in the catalogue by its type id
	 * @return             the request
	 */
	static CreateNormCalculationRequest toCreateRequest(final CalculationDraft draft, final String normName, final List<NormCalculationCatalogueEntry> incomeTypes) {
		if (draft.getCalculationFromDate() == null || draft.getCalculationToDate() == null) {
			throw Problem.valueOf(UNPROCESSABLE_CONTENT, "Normberäkningen saknar period. Fyll i Från och Till.");
		}
		final var customHouseholdSize = Boolean.TRUE.equals(draft.getHasCustomHouseholdSize());
		final var expenses = listOf(draft.getExpenses());
		final var request = new CreateNormCalculationRequest()
			.normName(normName)
			.fromDate(draft.getCalculationFromDate())
			.toDate(draft.getCalculationToDate())
			.customHouseholdSize(customHouseholdSize)
			.members(listOf(draft.getPersons()).stream()
				.filter(person -> !person.isDeleted() && person.getPartyId() != null)
				.map(NormCalculationRequestMapper::toMemberRequest)
				.toList())
			.incomes(listOf(draft.getIncomes()).stream()
				.filter(income -> !income.isDeleted() && (isNotZero(income.getApplicantEffectiveAmount()) || isNotZero(income.getCoapplicantEffectiveAmount())))
				.map(income -> toIncomeRequest(income, resolveIncomeTypeName(income, incomeTypes)))
				.toList())
			.expenses(toExpenseRequests(expenses.stream().filter(expense -> !BUCKET_SPECIAL_EXPENSE.equals(expense.getBucket()))))
			.specialExpenses(toExpenseRequests(Stream.concat(expenses.stream().filter(expense -> BUCKET_SPECIAL_EXPENSE.equals(expense.getBucket())),
				listOf(draft.getSpecialExpenses()).stream())))
			.finalize(false);
		if (customHouseholdSize) {
			request.householdSize(draft.getHouseholdSize());
		}
		return request;
	}

	private static NormCalculationMemberRequest toMemberRequest(final NormPersonRow person) {
		final var member = new NormCalculationMemberRequest()
			.partyId(person.getPartyId())
			.applicant(ROLE_APPLICANT.equals(person.getRole()))
			.included(person.isIncluded());
		Optional.ofNullable(person.getCaseworkerDays()).filter(days -> days > 0).ifPresent(member::days);
		return member;
	}

	// careM's own income type codes do not always equal Lifecare's, so a name the catalogue lacks falls back to the type
	// id.
	private static String resolveIncomeTypeName(final NormIncomeRow income, final List<NormCalculationCatalogueEntry> incomeTypes) {
		final var name = income.getTypeName();
		if ((name != null) && incomeTypes.stream().anyMatch(type -> name.trim().equalsIgnoreCase(Optional.ofNullable(type.getName()).map(String::trim).orElse(null)))) {
			return name;
		}
		return incomeTypes.stream()
			.filter(type -> (income.getTypeId() != null) && income.getTypeId().equals(type.getId()))
			.map(NormCalculationCatalogueEntry::getName)
			.findFirst()
			.orElse(name);
	}

	private static NormCalculationIncomeRequest toIncomeRequest(final NormIncomeRow income, final String typeName) {
		return new NormCalculationIncomeRequest()
			.typeName(typeName)
			.amountApplicant(income.getApplicantEffectiveAmount())
			.amountCoApplicant(income.getCoapplicantEffectiveAmount())
			.applicantDate(toSwedishDate(income.getApplicantAmountDate()))
			.coApplicantDate(toSwedishDate(income.getCoapplicantAmountDate()))
			.note(income.getNote());
	}

	// The dates are stored normalised to the JVM's zone, so the day is taken in Swedish time whatever zone that is.
	private static LocalDate toSwedishDate(final OffsetDateTime timestamp) {
		return Optional.ofNullable(timestamp).map(value -> value.atZoneSameInstant(SWEDEN).toLocalDate()).orElse(null);
	}

	private static List<NormCalculationExpenseRequest> toExpenseRequests(final Stream<NormExpenseRow> expenses) {
		return expenses
			.filter(expense -> !expense.isDeleted() && isNotZero(expense.getEffectiveAmount()))
			.map(expense -> new NormCalculationExpenseRequest()
				.typeName(Optional.ofNullable(expense.getCostTypeDisplayName()).orElse(expense.getCostType()))
				.appliedAmount(expense.getAppliedAmount())
				.approvedAmount(expense.getEffectiveAmount())
				.note(Optional.ofNullable(expense.getSpecification()).orElse(expense.getNote())))
			.toList();
	}

	/**
	 * Saves the beräkning again, as final when asked.
	 *
	 * @param  finalize whether to save it as final
	 * @return          the change
	 */
	static NormCalculationChange toSave(final boolean finalize) {
		return new NormCalculationChange().finalize(finalize);
	}

	/**
	 * A header change: the norm and the household size. The period is Lifecare's.
	 *
	 * @param  input the header change
	 * @return       the change
	 */
	static NormCalculationChange toHeaderChange(final NormHeaderInput input) {
		if (input.getNormType() != null || input.getCalculationFromDate() != null || input.getCalculationToDate() != null) {
			throw Problem.valueOf(UNPROCESSABLE_CONTENT, "Perioden ändras i Lifecare. Från Drakel går normen och hushållsstorleken att ändra.");
		}
		if (input.getNormId() == null && input.getHasCustomHouseholdSize() == null && input.getHouseholdSize() == null) {
			return new NormCalculationChange();
		}
		return new NormCalculationChange().header(new NormCalculationHeaderChange()
			.normId(input.getNormId())
			.customHouseholdSize(input.getHasCustomHouseholdSize())
			.householdSize(input.getHouseholdSize()));
	}

	static NormCalculationChange toIncomeAddition(final String typeName, final NormberakningRowInput input) {
		return new NormCalculationChange().income(withIncomeFields(new NormCalculationIncomeChange().action(ADD).typeName(typeName), input));
	}

	static NormCalculationChange toIncomeChange(final String rowId, final NormberakningRowInput input) {
		return new NormCalculationChange().income(withIncomeFields(new NormCalculationIncomeChange().action(CHANGE).rowId(rowId), input));
	}

	static NormCalculationChange toIncomeRemoval(final String rowId) {
		return new NormCalculationChange().income(new NormCalculationIncomeChange().action(REMOVE).rowId(rowId));
	}

	private static NormCalculationIncomeChange withIncomeFields(final NormCalculationIncomeChange income, final NormberakningRowInput input) {
		return income
			.amountApplicant(input.getApplicantCaseworkerAmount())
			.amountCoApplicant(input.getCoapplicantCaseworkerAmount())
			.applicantDate(toDay(input.getApplicantAmountDate()))
			.coApplicantDate(toDay(input.getCoapplicantAmountDate()))
			.note(input.getNote());
	}

	/** An utgift or, by the input's bucket, a levnadskostnad i övrigt of a type from Lifecare's catalogue. */
	static NormCalculationChange toExpenseAddition(final NormberakningRowInput input) {
		return new NormCalculationChange().expense(new NormCalculationExpenseChange()
			.action(ADD)
			.special(BUCKET_SPECIAL_EXPENSE.equals(input.getBucket()))
			.typeId(toExpenseTypeId(input.getCostType()))
			.appliedAmount(input.getAppliedAmount())
			.approvedAmount(Optional.ofNullable(input.getCaseworkerAmount()).orElse(input.getAppliedAmount()))
			.note(input.getNote()));
	}

	static NormCalculationChange toExpenseChange(final String rowId, final NormberakningRowInput input) {
		return new NormCalculationChange().expense(new NormCalculationExpenseChange()
			.action(CHANGE)
			.rowId(rowId)
			.appliedAmount(input.getAppliedAmount())
			.approvedAmount(input.getCaseworkerAmount())
			.note(input.getNote()));
	}

	static NormCalculationChange toExpenseRemoval(final String rowId) {
		return new NormCalculationChange().expense(new NormCalculationExpenseChange().action(REMOVE).rowId(rowId));
	}

	/** A member's days in the household and norm row; no days means the whole period. */
	static NormCalculationChange toMemberChange(final String rowId, final NormberakningRowInput input) {
		return new NormCalculationChange().member(new NormCalculationMemberChange()
			.rowId(rowId)
			.days(input.getCaseworkerDays())
			.normRowId(input.getNormRowId()));
	}

	private static Integer toExpenseTypeId(final String costType) {
		try {
			return Integer.valueOf(Optional.ofNullable(costType).orElse(""));
		} catch (final NumberFormatException _) {
			throw Problem.valueOf(UNPROCESSABLE_CONTENT, "Lifecare har ingen kostnadstyp \"%s\".".formatted(Optional.ofNullable(costType).orElse("")));
		}
	}

	/** The day of an ISO date or date-time, as the caseworker picked it. */
	private static LocalDate toDay(final String value) {
		if (value == null || value.isEmpty()) {
			return null;
		}
		try {
			return LocalDate.parse(value.substring(0, Math.min(10, value.length())));
		} catch (final DateTimeParseException _) {
			throw Problem.valueOf(BAD_REQUEST, "'%s' is not an ISO date or date-time".formatted(value));
		}
	}

	private static boolean isNotZero(final BigDecimal amount) {
		return amount != null && amount.signum() != 0;
	}

	private static <T> List<T> listOf(final List<T> list) {
		return Optional.ofNullable(list).orElse(List.of());
	}
}
