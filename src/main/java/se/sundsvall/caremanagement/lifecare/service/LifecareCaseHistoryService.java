package se.sundsvall.caremanagement.lifecare.service;

import generated.se.sundsvall.lifecareintegrator.Calculation;
import generated.se.sundsvall.lifecareintegrator.CalculationExpense;
import generated.se.sundsvall.lifecareintegrator.CalculationIncome;
import generated.se.sundsvall.lifecareintegrator.CalculationPerson;
import generated.se.sundsvall.lifecareintegrator.Decision;
import generated.se.sundsvall.lifecareintegrator.DocumentMetadata;
import generated.se.sundsvall.lifecareintegrator.FamilyCareDecisionDetails;
import generated.se.sundsvall.lifecareintegrator.Payment;
import generated.se.sundsvall.lifecareintegrator.RelatedPerson;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationExpenseView;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationIncomeView;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationPersonView;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationView;
import se.sundsvall.caremanagement.lifecare.service.model.DecisionPersonView;
import se.sundsvall.caremanagement.lifecare.service.model.DecisionView;
import se.sundsvall.caremanagement.lifecare.service.model.DocumentView;
import se.sundsvall.caremanagement.lifecare.service.model.PaymentView;

import static java.util.Optional.ofNullable;
import static se.sundsvall.caremanagement.lifecare.service.mapper.MapperUtil.toText;

/**
 * Reads a person's Lifecare FamilyCare case history — calculations, decisions, documents and payments — for the
 * caseworker-facing case view, and fetches a single document's content. Reduces the integrator's types to the display
 * projections in {@code lifecare.service.model}, so those types never leave this module.
 *
 * <p>
 * The list reads bound the FamilyCare query with ISO local dates; an empty/absent FamilyCare page maps to an empty
 * list. Calls propagate the integration's {@code BAD_GATEWAY} problem on failure — the caller decides whether to
 * treat the lookup as best-effort.
 * </p>
 */
@Service
public class LifecareCaseHistoryService {

	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;

	public LifecareCaseHistoryService(final LifecareIntegratorIntegration lifecareIntegratorIntegration) {
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
	}

	/**
	 * List the calculations registered on a person in the given period, newest-first as Lifecare returns them.
	 *
	 * @param  partyId  the person's partyId (the calculation owner)
	 * @param  fromDate the inclusive start of the listing period
	 * @param  toDate   the inclusive end of the listing period
	 * @return          the person's calculations in the period (empty when none)
	 */
	public List<CalculationView> listCalculations(final String municipalityId, final String errandId, final String partyId, final LocalDate fromDate, final LocalDate toDate) {
		return lifecareIntegratorIntegration.getCalculations(municipalityId, errandId, partyId, fromDate, toDate).stream()
			.map(LifecareCaseHistoryService::toCalculation)
			.toList();
	}

	/**
	 * List the decisions registered on a person in the given period, newest-first as Lifecare returns them.
	 *
	 * @param  partyId  the person's partyId (the decision owner)
	 * @param  fromDate the inclusive start of the listing period
	 * @param  toDate   the inclusive end of the listing period
	 * @return          the person's decisions in the period (empty when none)
	 */
	public List<DecisionView> listDecisions(final String municipalityId, final String errandId, final String partyId, final LocalDate fromDate, final LocalDate toDate) {
		return lifecareIntegratorIntegration.getDecisions(municipalityId, errandId, partyId, fromDate, toDate).stream()
			.map(LifecareCaseHistoryService::toDecision)
			.toList();
	}

	/**
	 * List the documents registered on a person in the given period (metadata only), newest-first as Lifecare returns
	 * them.
	 *
	 * @param  partyId  the person's partyId (the document owner)
	 * @param  fromDate the inclusive start of the listing period
	 * @param  toDate   the inclusive end of the listing period
	 * @return          the person's documents in the period (empty when none)
	 */
	public List<DocumentView> listDocuments(final String municipalityId, final String errandId, final String partyId, final LocalDate fromDate, final LocalDate toDate) {
		return lifecareIntegratorIntegration.getDocuments(municipalityId, errandId, partyId, fromDate, toDate).stream()
			.map(LifecareCaseHistoryService::toDocument)
			.toList();
	}

	/**
	 * List the payments registered on a person in the given period, as Lifecare returns them. The payment's person list
	 * (personal numbers) is not projected — see {@link PaymentView}.
	 *
	 * @param  partyId  the person's partyId (the payment owner)
	 * @param  fromDate the inclusive start of the listing period
	 * @param  toDate   the inclusive end of the listing period
	 * @return          the person's payments in the period (empty when none)
	 */
	public List<PaymentView> listPayments(final String municipalityId, final String errandId, final String partyId, final LocalDate fromDate, final LocalDate toDate) {
		return lifecareIntegratorIntegration.getPayments(municipalityId, errandId, partyId, fromDate, toDate).stream()
			.map(LifecareCaseHistoryService::toPayment)
			.toList();
	}

	/**
	 * Fetch a single document's content (the generated PDF) by its document id. The integrator refuses a document that
	 * is not the person's.
	 *
	 * @param  partyId the person the document belongs to
	 * @param  id      the document id ({@code DocumentView.id})
	 * @return         the raw document bytes (PDF)
	 */
	public byte[] documentContent(final String municipalityId, final String errandId, final String partyId, final String id) {
		return lifecareIntegratorIntegration.getDocumentContent(municipalityId, errandId, partyId, id);
	}

	private static CalculationView toCalculation(final Calculation dto) {
		return new CalculationView(
			dto.getId(),
			dto.getNorm(),
			toText(dto.getFromDate()),
			toText(dto.getToDate()),
			dto.getIncomeSum(),
			dto.getExpenseSum(),
			dto.getSpecialExpenseSum(),
			dto.getNormSum(),
			dto.getCommonHouseholdCost(),
			dto.getFamilyCost(),
			dto.getBalance(),
			dto.getTotalSum(),
			dto.getFinalCalculation(),
			ofNullable(dto.getPersons()).orElseGet(List::of).stream().map(LifecareCaseHistoryService::toCalculationPerson).toList(),
			ofNullable(dto.getIncomes()).orElseGet(List::of).stream().map(LifecareCaseHistoryService::toCalculationIncome).toList(),
			ofNullable(dto.getExpenses()).orElseGet(List::of).stream().map(LifecareCaseHistoryService::toCalculationExpense).toList(),
			ofNullable(dto.getSpecialExpenses()).orElseGet(List::of).stream().map(LifecareCaseHistoryService::toCalculationExpense).toList());
	}

	private static CalculationIncomeView toCalculationIncome(final CalculationIncome dto) {
		return new CalculationIncomeView(dto.getType(), dto.getAmountApplicant(), toText(dto.getApplicantSearchDate()), dto.getAmountCoApplicant(), toText(dto.getCoApplicantSearchDate()));
	}

	private static CalculationExpenseView toCalculationExpense(final CalculationExpense dto) {
		return new CalculationExpenseView(dto.getType(), dto.getAppliedAmount(), dto.getApprovedAmount());
	}

	private static CalculationPersonView toCalculationPerson(final CalculationPerson dto) {
		return new CalculationPersonView(dto.getName(), dto.getAmount(), toText(dto.getDeviationFromDate()), toText(dto.getDeviationToDate()));
	}

	private static DecisionView toDecision(final Decision dto) {
		final var details = ofNullable(dto.getFamilyCareDetails()).orElseGet(FamilyCareDecisionDetails::new);
		return new DecisionView(
			toDecisionId(dto.getDecisionId()),
			toText(dto.getDecided()),
			dto.getType(),
			toText(dto.getValidFrom()),
			toText(dto.getValidTo()),
			dto.getReason(),
			dto.getDecisionMaker(),
			details.getOrganization(),
			details.getServiceId(),
			dto.getAmount(),
			details.getCoApplicant(),
			details.getReasonCoApplicant(),
			ofNullable(details.getPersons()).orElseGet(List::of).stream().map(LifecareCaseHistoryService::toDecisionPerson).toList());
	}

	/** The integrator carries a decision id as text; one that is not a number becomes {@code null}. */
	private static Integer toDecisionId(final String value) {
		try {
			return ofNullable(value).map(Integer::valueOf).orElse(null);
		} catch (final NumberFormatException e) {
			return null;
		}
	}

	private static DecisionPersonView toDecisionPerson(final RelatedPerson dto) {
		return new DecisionPersonView(dto.getName(), dto.getCoApplicant());
	}

	/** The integrator never carries the owner id: for some owner types it is a personal identity number. */
	private static DocumentView toDocument(final DocumentMetadata dto) {
		return new DocumentView(dto.getId(), dto.getTitle(), toText(dto.getDate()), dto.getDocumentType(), null, dto.getOwnerType());
	}

	private static PaymentView toPayment(final Payment dto) {
		return new PaymentView(
			dto.getId(),
			dto.getAmount(),
			dto.getPaymentMethod(),
			toText(dto.getPayDate()),
			dto.getClearing(),
			dto.getAccountNumber(),
			dto.getName(),
			dto.getStreetAddress(),
			dto.getCareOfAddress(),
			dto.getPostalCode(),
			dto.getPostalAddress(),
			dto.getMessage(),
			dto.getConcernedMonth());
	}
}
