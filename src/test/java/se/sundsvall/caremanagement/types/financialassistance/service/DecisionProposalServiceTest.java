package se.sundsvall.caremanagement.types.financialassistance.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.lifecare.service.LifecareCaseHistoryService;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationExpenseView;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationView;
import se.sundsvall.caremanagement.lifecare.service.model.DecisionView;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CalculationDraft;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormExpenseRow;
import se.sundsvall.caremanagement.types.financialassistance.api.model.Warning;
import se.sundsvall.caremanagement.types.financialassistance.configuration.DecisionProposalProperties;
import se.sundsvall.dept44.problem.Problem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static se.sundsvall.caremanagement.types.financialassistance.service.DecisionProposalService.DEFAULT_REASON_OPTIONS;
import static se.sundsvall.caremanagement.types.financialassistance.service.WarningService.DECISION_PROPOSAL_TYPES;

@ExtendWith(MockitoExtension.class)
class DecisionProposalServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "my-namespace";
	private static final String ERRAND_ID = "errand-1";
	private static final String APPLICANT = "pnr-a";
	private static final YearMonth MONTH = YearMonth.parse("2026-06");

	@Mock
	private ProposalBasisService proposalBasisServiceMock;

	@Mock
	private LifecareCaseHistoryService lifecareCaseHistoryServiceMock;

	@Mock
	private WarningService warningServiceMock;

	@Spy
	private LifecareDecisionFilter lifecareDecisionFilterSpy = new LifecareDecisionFilter(Set.of(2));

	@Spy
	private DecisionProposalProperties properties = new DecisionProposalProperties(36);

	@InjectMocks
	private DecisionProposalService service;

	private static CalculationDraft draft() {
		return CalculationDraft.create()
			.withApplicationMonth("2026-06")
			.withCalculationFromDate(LocalDate.parse("2026-06-01"))
			.withCalculationToDate(LocalDate.parse("2026-06-30"))
			.withIncomeSum(new BigDecimal("3000"))
			.withExpenseSum(new BigDecimal("800"))
			.withSpecialExpenseSum(new BigDecimal("250"));
	}

	private static ProposalBasisService.ProposalBasis basis(final CalculationDraft draft, final Optional<String> applicant, final Optional<BigDecimal> normSum) {
		return basis(draft, applicant, normSum, Optional.empty());
	}

	private static ProposalBasisService.ProposalBasis basis(final CalculationDraft draft, final Optional<String> applicant, final Optional<BigDecimal> normSum,
		final Optional<Integer> lifecareServiceId) {
		final var household = new HouseholdPartyService.Household(applicant, false, Optional.empty(), Optional.empty());
		final var estimatedAmount = normSum.map(norm -> norm.add(new BigDecimal("1050")).subtract(new BigDecimal("3000")));
		return new ProposalBasisService.ProposalBasis(draft, household, Optional.of(MONTH), normSum, estimatedAmount, estimatedAmount.map(amount -> ProposalBasisService.AMOUNT_BASIS_ESTIMATE),
			lifecareServiceId, Optional.empty());
	}

	private static DecisionView decision(final String type, final String reason) {
		return decision(type, reason, null, null);
	}

	private static DecisionView decision(final String type, final String reason, final String coApplicant, final String coApplicantReason) {
		return new DecisionView(1, "2026-04-28", type, "2026-05-01", "2026-05-31", reason, "Anna", "IFO", 2, new BigDecimal("8500"), coApplicant, coApplicantReason, List.of());
	}

	private static DecisionView otherDecision(final String type, final Integer serviceId, final String fromDate) {
		return new DecisionView(2, "2026-05-02", type, fromDate, "", "", "Anna", "IFO", serviceId, BigDecimal.ZERO, null, "", List.of());
	}

	@Test
	void bifallWithPreviousReason() {
		final var draft = draft();
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(basis(draft, Optional.of(APPLICANT), Optional.of(new BigDecimal("6200"))));
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2025-06-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(List.of(decision("Bifall", "Boendekostnad"), decision("Avslag", "Äldre")));
		when(warningServiceMock.reconcileByTypes(ERRAND_ID, DECISION_PROPOSAL_TYPES, Set.of(), List.of())).thenReturn(List.of());

		final var proposal = service.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(proposal.getOutcome()).isEqualTo("BIFALL");
		assertThat(proposal.getOutcomeOptions()).extracting("code").containsExactly("BIFALL", "DELAVSLAG", "AVSLAG");
		assertThat(proposal.getPeriodFrom()).isEqualTo(LocalDate.parse("2026-06-01"));
		assertThat(proposal.getPeriodTo()).isEqualTo(LocalDate.parse("2026-06-30"));
		assertThat(proposal.getConcernedMonth()).isEqualTo("2026-06");
		assertThat(proposal.getEstimatedAmount()).isEqualByComparingTo("4250");
		assertThat(proposal.getAmountBasis()).isEqualTo(ProposalBasisService.AMOUNT_BASIS_ESTIMATE);
		assertThat(proposal.getNormSum()).isEqualByComparingTo("6200");
		assertThat(proposal.getIncomeSum()).isEqualByComparingTo("3000");
		assertThat(proposal.getExpenseSum()).isEqualByComparingTo("800");
		assertThat(proposal.getSpecialExpenseSum()).isEqualByComparingTo("250");
		assertThat(proposal.getExplanation()).isNull();
		assertThat(proposal.getReason()).isEqualTo("Boendekostnad");
		assertThat(proposal.getReasonOptions()).containsExactlyElementsOf(withPreviousReason("Boendekostnad")); // outside the catalogue → appended
		assertThat(proposal.getCoApplicantReason()).isNull(); // the decision had no co-applicant
		assertThat(proposal.getPreviousDecision().getType()).isEqualTo("Bifall");
		assertThat(proposal.getWarnings()).isEmpty();
	}

	@Test
	void previousDecisionIsTakenFromTheErrandsOwnInsats() {
		// A decision's ServiceId is the person's insats — 25 here, not the configured 2 — so the errand's own decides.
		final var ownInsats = new DecisionView(3, "2026-05-28", "Bifall", "2026-06-01", "2026-06-30", "Arbetslös, ingen ersättning/stöd", "Anna", "IFO", 25,
			new BigDecimal("5000"), null, null, List.of());
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(basis(draft(), Optional.of(APPLICANT), Optional.of(new BigDecimal("6200")), Optional.of(25)));
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2025-06-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(List.of(otherDecision("Vux-beslut", 2, "2026-06-01"), ownInsats));
		when(warningServiceMock.reconcileByTypes(ERRAND_ID, DECISION_PROPOSAL_TYPES, Set.of(), List.of())).thenReturn(List.of());

		final var proposal = service.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(proposal.getPreviousDecision().getType()).isEqualTo("Bifall");
		assertThat(proposal.getReason()).isEqualTo("Arbetslös, ingen ersättning/stöd");
	}

	@Test
	void delavslagRaisesOneWarningPerPartiallyRejectedExpenseAndAdvanceWarning() {
		final var draft = draft().withExpenses(List.of(
			NormExpenseRow.create().withCostType("RENT").withAppliedAmount(new BigDecimal("9000")).withEffectiveAmount(new BigDecimal("8000")),
			NormExpenseRow.create().withCostType("OTHER").withOtherSubType("Busskort").withAppliedAmount(new BigDecimal("500"))));
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(basis(draft, Optional.of(APPLICANT), Optional.of(new BigDecimal("6200"))));
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2025-06-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(List.of(decision("Förskott på förmån", "Arbetslös, ingen ersättning/stöd")));
		final var reconciled = List.of(Warning.create().withType("EXPENSE_PARTIALLY_REJECTED"));
		final var captor = ArgumentCaptor.forClass(List.class);
		when(warningServiceMock.reconcileByTypes(eq(ERRAND_ID), eq(DECISION_PROPOSAL_TYPES), eq(Set.of()), captor.capture())).thenReturn(reconciled);

		final var proposal = service.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(proposal.getOutcome()).isEqualTo("DELAVSLAG");
		assertThat(proposal.getReason()).isEqualTo("Arbetslös, ingen ersättning/stöd");
		assertThat(proposal.getReasonOptions()).containsExactlyElementsOf(DEFAULT_REASON_OPTIONS); // already in the catalogue → no duplicate
		assertThat(proposal.getWarnings()).containsExactlyElementsOf(reconciled);
		@SuppressWarnings("unchecked")
		final List<WarningService.WarningInput> inputs = captor.getValue();
		assertThat(inputs).extracting(WarningService.WarningInput::type, WarningService.WarningInput::sourceKey, WarningService.WarningInput::message).containsExactly(
			tuple("PREVIOUS_DECISION_ADVANCE_ON_BENEFIT", "previous-decision", "Föregående beslut i Lifecare var förskott på förmån – kontrollera vilket beslut som ska fattas"),
			tuple("EXPENSE_PARTIALLY_REJECTED", "RENT", "Ansökt belopp för Boendekostnad är 9000 kronor, 1000 kronor har inte godkänts – delavslag"),
			tuple("EXPENSE_PARTIALLY_REJECTED", "OTHER:Busskort", "Ansökt belopp för Övriga utgifter (Busskort) är 500 kronor, 500 kronor har inte godkänts – delavslag"));
	}

	@Test
	void theSavedLifecareCalculationDecidesOnceThereIsOne() {
		// The draft still has the rent cut to 8 000; the caseworker has since approved it in full in Lifecare and cut the
		// dental care instead. The warnings, the outcome and the sums follow Lifecare, not the frozen draft.
		final var draft = draft().withExpenses(List.of(
			NormExpenseRow.create().withCostType("RENT").withAppliedAmount(new BigDecimal("9000")).withEffectiveAmount(new BigDecimal("8000"))));
		final var saved = new CalculationView(31, "Riksnorm 2026", "2026-06-01", "2026-06-30", new BigDecimal("-3500"), new BigDecimal("-9000"), new BigDecimal("-1500"),
			new BigDecimal("-6200"), null, null, new BigDecimal("-13200"), null, false, List.of(), List.of(),
			List.of(new CalculationExpenseView("Boendekostnad", new BigDecimal("9000"), new BigDecimal("9000"))),
			List.of(new CalculationExpenseView("Tandvård", new BigDecimal("2000"), new BigDecimal("1500"))));
		final var household = new HouseholdPartyService.Household(Optional.of(APPLICANT), false, Optional.empty(), Optional.empty());
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(new ProposalBasisService.ProposalBasis(draft, household, Optional.of(MONTH),
			Optional.of(new BigDecimal("6200")), Optional.of(new BigDecimal("13200")), Optional.of(ProposalBasisService.AMOUNT_BASIS_LIFECARE_CALCULATION), Optional.empty(),
			Optional.of(saved)));
		when(lifecareCaseHistoryServiceMock.listDecisions(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT), any(LocalDate.class), any(LocalDate.class))).thenReturn(List.of());
		final var captor = ArgumentCaptor.forClass(List.class);
		when(warningServiceMock.reconcileByTypes(eq(ERRAND_ID), eq(DECISION_PROPOSAL_TYPES), eq(Set.of()), captor.capture())).thenReturn(List.of());

		final var proposal = service.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(proposal.getOutcome()).isEqualTo("DELAVSLAG");
		assertThat(proposal.getIncomeSum()).isEqualByComparingTo("3500");
		assertThat(proposal.getExpenseSum()).isEqualByComparingTo("9000");
		assertThat(proposal.getSpecialExpenseSum()).isEqualByComparingTo("1500");
		@SuppressWarnings("unchecked")
		final List<WarningService.WarningInput> inputs = captor.getValue();
		assertThat(inputs).extracting(WarningService.WarningInput::sourceKey, WarningService.WarningInput::message).containsExactly(
			tuple("DENTAL_CARE", "Ansökt belopp för Tandvård är 2000 kronor, 500 kronor har inte godkänts – delavslag"));
	}

	@Test
	void recoveryClaimsInLifecareAreShownOnTheDecisionTab() {
		// FLAG-05: a decision mot återbetalning within 36 months is flagged; the eftergift and the ordinary bifall are not.
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(basis(draft(), Optional.of(APPLICANT), Optional.of(new BigDecimal("6200"))));
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2025-06-01"), LocalDate.parse("2026-06-30"))).thenReturn(List.of());
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2023-06-01"), LocalDate.parse("2026-06-30"))).thenReturn(List.of(
			new DecisionView(41, "2024-02-10T00:00:00", "EK Bistånd mot återbetalning 9 kap 1 § SoL", "2024-02-01", "2024-02-29", "", "Anna", "IFO", 2, new BigDecimal("3200.00"), null, null,
				List.of()),
			new DecisionView(42, "2024-03-10", "EK Återkrav", null, null, "", "Anna", "IFO", 2, null, null, null, List.of()),
			new DecisionView(43, "2024-05-10", "EK Bistånd som eftergift", "2024-02-01", "2024-02-29", "", "Anna", "IFO", 2, new BigDecimal("3200"), null, null, List.of()),
			decision("Ek Ekonomiskt bistånd 12 kap 1, 7 §§ SoL, bifall", "Arbetslös, ingen ersättning/stöd")));
		final var captor = ArgumentCaptor.forClass(List.class);
		when(warningServiceMock.reconcileByTypes(eq(ERRAND_ID), eq(DECISION_PROPOSAL_TYPES), eq(Set.of()), captor.capture())).thenReturn(List.of());

		service.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		@SuppressWarnings("unchecked")
		final List<WarningService.WarningInput> inputs = captor.getValue();
		assertThat(inputs).extracting(WarningService.WarningInput::type, WarningService.WarningInput::sourceKey, WarningService.WarningInput::message).containsExactly(
			tuple("RECOVERY_CLAIM", "recovery-claim:41",
				"Återkrav i Lifecare: EK Bistånd mot återbetalning 9 kap 1 § SoL, beslutat 2024-02-10 för 2024-02-01–2024-02-29, 3200 kronor – kontrollera återbetalning och saldo i Lifecare"),
			tuple("RECOVERY_CLAIM", "recovery-claim:42",
				"Återkrav i Lifecare: EK Återkrav, beslutat 2024-03-10 för okänd period – kontrollera återbetalning och saldo i Lifecare"));
	}

	@Test
	void theRecoveryClaimLookbackIsConfigurable() {
		final var configured = new DecisionProposalService(proposalBasisServiceMock, lifecareCaseHistoryServiceMock, warningServiceMock, lifecareDecisionFilterSpy,
			new DecisionProposalProperties(24));
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(basis(draft(), Optional.of(APPLICANT), Optional.of(new BigDecimal("6200"))));
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2025-06-01"), LocalDate.parse("2026-06-30"))).thenReturn(List.of());
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2024-06-01"), LocalDate.parse("2026-06-30"))).thenReturn(List.of());

		configured.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		// 24 months back from June 2026, not the default 36.
		verify(lifecareCaseHistoryServiceMock).listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2024-06-01"), LocalDate.parse("2026-06-30"));
	}

	@Test
	void aFailedRecoveryClaimReadRaisesTheReadFailureAndLeavesTheClaimsAsTheyWere() {
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(basis(draft(), Optional.of(APPLICANT), Optional.of(new BigDecimal("6200"))));
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2025-06-01"), LocalDate.parse("2026-06-30"))).thenReturn(List.of());
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2023-06-01"), LocalDate.parse("2026-06-30")))
			.thenThrow(Problem.valueOf(BAD_GATEWAY, "down"));
		final var claim = Warning.create().withType("RECOVERY_CLAIM").withCreated(OffsetDateTime.parse("2026-06-01T08:00:00Z"));
		final var readFailure = Warning.create().withType("LIFECARE_READ_FAILED").withCreated(OffsetDateTime.parse("2026-06-02T08:00:00Z"));
		when(warningServiceMock.reconcileByTypes(ERRAND_ID, DECISION_PROPOSAL_TYPES, Set.of("RECOVERY_CLAIM"), List.of())).thenReturn(List.of(claim));
		// lenient: the same method is also called, unstubbed, for the previous-decision read
		lenient().when(warningServiceMock.reconcileLifecareReadFailure(ERRAND_ID, "lifecare-read:recovery-claims", true)).thenReturn(List.of(readFailure));

		final var proposal = service.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		// The proposal is still computed, the claim already shown stays, and the failure is shown next to it.
		assertThat(proposal.getOutcome()).isEqualTo("BIFALL");
		assertThat(proposal.getWarnings()).containsExactly(claim, readFailure);
		// The previous-decision read succeeded, so its read-failure warning is closed.
		verify(warningServiceMock).reconcileLifecareReadFailure(ERRAND_ID, "lifecare-read:previous-decision", false);
	}

	@Test
	void aBifallReasonIsNotProposedOnAnAvslag() {
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(basis(draft(), Optional.of(APPLICANT), Optional.of(new BigDecimal("1000"))));
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2025-06-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(List.of(decision("EK Försörjningsstöd 4 kap 1 § SoL, bifall", "Boendekostnad", "Medsökande", "Sjukskriven")));
		when(warningServiceMock.reconcileByTypes(ERRAND_ID, DECISION_PROPOSAL_TYPES, Set.of(), List.of())).thenReturn(List.of());

		final var proposal = service.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(proposal.getOutcome()).isEqualTo("AVSLAG");
		assertThat(proposal.getReason()).isNull();
		assertThat(proposal.getCoApplicantReason()).isNull();
		assertThat(proposal.getReasonOptions()).containsExactlyElementsOf(DEFAULT_REASON_OPTIONS);
		assertThat(proposal.getPreviousDecision().getReason()).isEqualTo("Boendekostnad"); // still shown as history
	}

	@Test
	void anAvslagReasonCarriesOverToAnAvslag() {
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(basis(draft(), Optional.of(APPLICANT), Optional.of(new BigDecimal("1000"))));
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2025-06-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(List.of(decision("EK Försörjningsstöd 4 kap 1 § SoL, avslag", "Boendekostnad")));
		when(warningServiceMock.reconcileByTypes(ERRAND_ID, DECISION_PROPOSAL_TYPES, Set.of(), List.of())).thenReturn(List.of());

		final var proposal = service.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(proposal.getOutcome()).isEqualTo("AVSLAG");
		assertThat(proposal.getReason()).isEqualTo("Boendekostnad");
	}

	@Test
	void avslagWhenTheEstimateIsNotPositive() {
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(basis(draft(), Optional.of(APPLICANT), Optional.of(new BigDecimal("1000"))));
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2025-06-01"), LocalDate.parse("2026-06-30"))).thenReturn(List.of());
		when(warningServiceMock.reconcileByTypes(ERRAND_ID, DECISION_PROPOSAL_TYPES, Set.of(), List.of())).thenReturn(List.of());

		final var proposal = service.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(proposal.getEstimatedAmount()).isEqualByComparingTo("-950");
		assertThat(proposal.getOutcome()).isEqualTo("AVSLAG");
		assertThat(proposal.getReason()).isNull();
		assertThat(proposal.getPreviousDecision()).isNull();
	}

	@Test
	void noNormMeansNoOutcomeButAnExplanation() {
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(basis(draft(), Optional.empty(), Optional.empty()));
		when(warningServiceMock.reconcileByTypes(ERRAND_ID, DECISION_PROPOSAL_TYPES, Set.of(), List.of())).thenReturn(List.of());

		final var proposal = service.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(proposal.getOutcome()).isNull();
		assertThat(proposal.getEstimatedAmount()).isNull();
		assertThat(proposal.getAmountBasis()).isNull();
		assertThat(proposal.getExplanation()).isEqualTo("Ingen norm kunde läsas från Lifecare – beloppet kunde inte beräknas.");
		verifyNoInteractions(lifecareCaseHistoryServiceMock);
	}

	@Test
	void aFailedLifecareDecisionReadRaisesTheReadFailureAndLeavesTheAdvanceWarningAsItWas() {
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(basis(draft(), Optional.of(APPLICANT), Optional.of(new BigDecimal("6200"))));
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2025-06-01"), LocalDate.parse("2026-06-30"))).thenThrow(Problem.valueOf(BAD_GATEWAY, "down"));
		when(warningServiceMock.reconcileByTypes(ERRAND_ID, DECISION_PROPOSAL_TYPES, Set.of("PREVIOUS_DECISION_ADVANCE_ON_BENEFIT"), List.of())).thenReturn(List.of());

		final var proposal = service.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(proposal.getOutcome()).isEqualTo("BIFALL");
		assertThat(proposal.getPreviousDecision()).isNull();
		verify(warningServiceMock).reconcileByTypes(ERRAND_ID, DECISION_PROPOSAL_TYPES, Set.of("PREVIOUS_DECISION_ADVANCE_ON_BENEFIT"), List.of());
		verify(warningServiceMock).reconcileLifecareReadFailure(ERRAND_ID, "lifecare-read:previous-decision", true);
		verify(warningServiceMock).reconcileLifecareReadFailure(ERRAND_ID, "lifecare-read:recovery-claims", false);
	}

	@Test
	void theCoApplicantsOrsakIsProposedFromTheSamePreviousDecision() {
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(basis(draft(), Optional.of(APPLICANT), Optional.of(new BigDecimal("6200"))));
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2025-06-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(List.of(decision("Bifall", "Arbetslös, ingen ersättning/stöd", "Astrid Testsson", "Hemarbetande")));
		when(warningServiceMock.reconcileByTypes(ERRAND_ID, DECISION_PROPOSAL_TYPES, Set.of(), List.of())).thenReturn(List.of());

		final var proposal = service.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(proposal.getReason()).isEqualTo("Arbetslös, ingen ersättning/stöd"); // in the catalogue
		assertThat(proposal.getCoApplicantReason()).isEqualTo("Hemarbetande");
		assertThat(proposal.getReasonOptions()).containsExactlyElementsOf(withPreviousReason("Hemarbetande")); // only the co-applicant's is outside it
		assertThat(proposal.getPreviousDecision().getCoApplicant()).isEqualTo("Astrid Testsson");
		assertThat(proposal.getPreviousDecision().getCoApplicantReason()).isEqualTo("Hemarbetande");
	}

	@Test
	void aBlankCoApplicantReasonIsNoProposal() {
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(basis(draft(), Optional.of(APPLICANT), Optional.of(new BigDecimal("6200"))));
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2025-06-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(List.of(decision("Bifall", "Utan försörjningshinder", "Astrid Testsson", "  ")));
		when(warningServiceMock.reconcileByTypes(ERRAND_ID, DECISION_PROPOSAL_TYPES, Set.of(), List.of())).thenReturn(List.of());

		final var proposal = service.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(proposal.getCoApplicantReason()).isNull();
		assertThat(proposal.getReasonOptions()).containsExactlyElementsOf(DEFAULT_REASON_OPTIONS);
	}

	@Test
	void thePreviousDecisionIsTheNewestEbDecisionCoveringAPeriod() {
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(basis(draft(), Optional.of(APPLICANT), Optional.of(new BigDecimal("6200"))));
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2025-06-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(List.of(
				otherDecision("Vux Individuellt behovsprövad öppenvård 11 kap 1 § SoL, bifall", 21, ""),
				otherDecision("Utredning 14 Kap 2 § SoL inleds", 0, ""),
				otherDecision("EK Beslut om ekonomiskt bistånd under nuvarande förhållande", 2, ""),
				otherDecision("Okänd tjänst", null, "2026-05-01"),
				decision("Ek Ekonomiskt bistånd 12 kap 1, 7 §§ SoL, bifall", "Arbetslös, ingen ersättning/stöd"),
				decision("Ek Ekonomiskt bistånd 12 kap 1, 7 §§ SoL, bifall", "Arbetar heltid, otillräcklig inkomst")));
		when(warningServiceMock.reconcileByTypes(ERRAND_ID, DECISION_PROPOSAL_TYPES, Set.of(), List.of())).thenReturn(List.of());

		final var proposal = service.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(proposal.getPreviousDecision().getType()).isEqualTo("Ek Ekonomiskt bistånd 12 kap 1, 7 §§ SoL, bifall");
		assertThat(proposal.getReason()).isEqualTo("Arbetslös, ingen ersättning/stöd");
	}

	@Test
	void noEbDecisionMeansNoPreviousDecision() {
		when(proposalBasisServiceMock.basis(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(basis(draft(), Optional.of(APPLICANT), Optional.of(new BigDecimal("6200"))));
		when(lifecareCaseHistoryServiceMock.listDecisions(MUNICIPALITY_ID, ERRAND_ID, APPLICANT, LocalDate.parse("2025-06-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(List.of(otherDecision("BoU Avgift förälder grundbeslut", 16, ""), otherDecision("EK Beslut om ekonomiskt bistånd under nuvarande förhållande", 2, "")));
		when(warningServiceMock.reconcileByTypes(ERRAND_ID, DECISION_PROPOSAL_TYPES, Set.of(), List.of())).thenReturn(List.of());

		final var proposal = service.get(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(proposal.getPreviousDecision()).isNull();
		assertThat(proposal.getReason()).isNull();
	}

	@Test
	void theOrsakCatalogueIsLifecaresOwnList() {
		assertThat(DEFAULT_REASON_OPTIONS)
			.hasSize(23)
			.doesNotHaveDuplicates()
			.startsWith("Arbetar deltid ofrivilligt, otillräcklig inkomst")
			.contains("Sjukskriven m läkarintyg, ingen sjukpenning", "Etableringsers. saknas (prestationsförmåga <25%)")
			.endsWith("Utan försörjningshinder")
			.doesNotContain("Arbetar deltid, ofrivilligt", "Arbetslös", "Sjukskriven med läkarintyg"); // dropdown group headings are not pickable
	}

	private static List<String> withPreviousReason(final String reason) {
		return Stream.concat(DEFAULT_REASON_OPTIONS.stream(), Stream.of(reason)).toList();
	}
}
