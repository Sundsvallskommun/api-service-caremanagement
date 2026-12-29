package se.sundsvall.caremanagement.types.financialassistance.service;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.lifecare.service.LifecareCaseHistoryService;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationView;
import se.sundsvall.caremanagement.lifecare.service.model.DecisionView;
import se.sundsvall.caremanagement.types.financialassistance.api.model.DecisionProposal;
import se.sundsvall.caremanagement.types.financialassistance.api.model.Warning;
import se.sundsvall.caremanagement.types.financialassistance.configuration.DecisionProposalProperties;
import se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceSchema;
import se.sundsvall.caremanagement.types.financialassistance.service.mapper.ProposalMapper;

import static java.util.Comparator.comparing;
import static java.util.Comparator.naturalOrder;
import static java.util.Comparator.nullsLast;
import static org.springframework.util.StringUtils.hasText;
import static se.sundsvall.caremanagement.types.financialassistance.service.ProposalBasisService.EXPLANATION_NO_NORM;
import static se.sundsvall.caremanagement.types.financialassistance.service.WarningService.DECISION_PROPOSAL_TYPES;
import static se.sundsvall.caremanagement.types.financialassistance.service.WarningService.PREVIOUS_DECISION_TYPES;
import static se.sundsvall.caremanagement.types.financialassistance.service.WarningService.RECOVERY_CLAIM_TYPES;
import static se.sundsvall.caremanagement.types.financialassistance.service.WarningService.SOURCE_KEY_LIFECARE_PREVIOUS_DECISION;
import static se.sundsvall.caremanagement.types.financialassistance.service.WarningService.SOURCE_KEY_LIFECARE_RECOVERY_CLAIMS;
import static se.sundsvall.caremanagement.types.financialassistance.service.WarningService.TYPE_EXPENSE_PARTIALLY_REJECTED;
import static se.sundsvall.caremanagement.types.financialassistance.service.WarningService.TYPE_PREVIOUS_DECISION_ADVANCE_ON_BENEFIT;
import static se.sundsvall.caremanagement.types.financialassistance.service.WarningService.TYPE_RECOVERY_CLAIM;

@Service
@EnableConfigurationProperties(DecisionProposalProperties.class)
public class DecisionProposalService {

	private static final Logger LOG = LoggerFactory.getLogger(DecisionProposalService.class);

	static final int PREVIOUS_DECISION_LOOKBACK_MONTHS = 12;

	// Lifecare's reason dropdown, in its order: FamilyCare exposes no reason catalogue over the API.
	static final List<String> DEFAULT_REASON_OPTIONS = List.of(
		"Arbetar deltid ofrivilligt, otillräcklig inkomst",
		"Arbetar deltid ofrivilligt, väntar på inkomst",
		"Arbetar heltid, otillräcklig inkomst",
		"Arbetar heltid, väntar på inkomst",
		"Arbetshinder, sociala skäl",
		"Arbetslös, ingen ersättning/stöd",
		"Arbetslös, otillräcklig ersättning/stöd",
		"Arbetslös, väntar på ersättning/stöd",
		"Ensamkommande ungdom 18-20 år, gymnasiestuderande",
		"Etableringsers. saknas (prestationsförmåga <25%)",
		"Etableringsersättning otillräcklig",
		"Etableringsersättning, väntar på",
		"Föräldrapenning otillräcklig",
		"Föräldrapenning, väntar på",
		"Pension/Äldreförsörjningsstöd otillräcklig",
		"Pension/Äldreförsörjningsstöd, Väntar på",
		"Saknar barnomsorg",
		"Sjuk/Aktivitetsersättning, otillräcklig ersättning",
		"Sjuk/Aktivitetsersättning, väntar på ersättning",
		"Sjukskriven m läkarintyg, ingen sjukpenning",
		"Sjukskriven m läkarintyg, otillräcklig sjukpenning",
		"Sjukskriven m läkarintyg, väntar på sjukpenning",
		"Utan försörjningshinder");

	static final String WARNING_PREVIOUS_DECISION_ADVANCE_ON_BENEFIT = "Föregående beslut i Lifecare var förskott på förmån – kontrollera vilket beslut som ska fattas";
	static final String WARNING_RECOVERY_CLAIM = "Återkrav i Lifecare: %s, beslutat %s för %s – kontrollera återbetalning och saldo i Lifecare";
	static final String WARNING_EXPENSE_PARTIALLY_REJECTED = "Ansökt belopp för %s är %s kronor, %s kronor har inte godkänts – delavslag";

	private final ProposalBasisService proposalBasisService;
	private final LifecareCaseHistoryService lifecareCaseHistoryService;
	private final WarningService warningService;
	private final LifecareDecisionFilter lifecareDecisionFilter;
	private final DecisionProposalProperties properties;

	DecisionProposalService(final ProposalBasisService proposalBasisService, final LifecareCaseHistoryService lifecareCaseHistoryService,
		final WarningService warningService, final LifecareDecisionFilter lifecareDecisionFilter, final DecisionProposalProperties properties) {
		this.proposalBasisService = proposalBasisService;
		this.lifecareCaseHistoryService = lifecareCaseHistoryService;
		this.warningService = warningService;
		this.lifecareDecisionFilter = lifecareDecisionFilter;
		this.properties = properties;
	}

	@Transactional
	public DecisionProposal get(final String municipalityId, final String namespace, final String errandId) {
		final var basis = proposalBasisService.basis(municipalityId, namespace, errandId);
		final var draft = basis.draft();
		final var previousDecisionRead = basis.household().applicantPartyId()
			.flatMap(applicant -> basis.applicationMonth().map(month -> previousDecision(municipalityId, errandId, applicant, month, basis.lifecareServiceId())))
			.orElseGet(() -> LifecareRead.succeeded(Optional.<DecisionView>empty()));
		final var previousDecision = previousDecisionRead.value();
		final var saved = basis.savedCalculation();
		final var partiallyRejected = saved.map(ProposalMapper::partiallyRejectedExpenses).orElseGet(() -> ProposalMapper.partiallyRejectedExpenses(draft));
		final var outcome = basis.estimatedAmount().map(amount -> ProposalMapper.outcome(amount, partiallyRejected));
		final var reasonSource = previousDecision.filter(decision -> ProposalMapper.reasonCarriesOver(outcome, decision));
		final var reason = reasonSource.map(DecisionView::reason).filter(text -> hasText(text));
		final var coApplicantReason = reasonSource.map(DecisionView::reasonCoApplicant).filter(text -> hasText(text));

		final var recoveryClaimsRead = basis.household().applicantPartyId()
			.flatMap(applicant -> basis.applicationMonth().map(month -> recoveryClaims(municipalityId, errandId, applicant, month)))
			.orElseGet(() -> LifecareRead.succeeded(List.<DecisionView>of()));

		final var warnings = warnings(errandId, previousDecisionRead, recoveryClaimsRead,
			warningInputs(previousDecision, partiallyRejected, recoveryClaimsRead.value()));

		return DecisionProposal.create()
			.withOutcome(outcome.orElse(null))
			.withOutcomeOptions(FinancialAssistanceSchema.decisionOptions())
			.withPeriodFrom(draft.getCalculationFromDate())
			.withPeriodTo(draft.getCalculationToDate())
			.withConcernedMonth(basis.applicationMonth().map(YearMonth::toString).orElse(null))
			.withEstimatedAmount(basis.estimatedAmount().orElse(null))
			.withAmountBasis(basis.amountBasis().orElse(null))
			.withNormSum(basis.normSum().orElse(null))
			.withIncomeSum(saved.map(CalculationView::incomeSum).map(BigDecimal::abs).orElseGet(draft::getIncomeSum))
			.withExpenseSum(saved.map(CalculationView::expenseSum).map(BigDecimal::abs).orElseGet(draft::getExpenseSum))
			.withSpecialExpenseSum(saved.map(CalculationView::specialExpenseSum).map(BigDecimal::abs).orElseGet(draft::getSpecialExpenseSum))
			.withExplanation(explanation(basis))
			.withReason(reason.orElse(null))
			.withReasonOptions(reasonOptions(reason, coApplicantReason))
			.withCoApplicantReason(coApplicantReason.orElse(null))
			.withPreviousDecision(previousDecision.map(ProposalMapper::toPreviousDecision).orElse(null))
			.withWarnings(warnings);
	}

	// A failed read must not pass for "nothing there", or the warnings that depend on it would be auto-closed.
	private record LifecareRead<T>(T value, boolean failed) {

		static <T> LifecareRead<T> succeeded(final T value) {
			return new LifecareRead<>(value, false);
		}

		static <T> LifecareRead<T> failed(final T emptyValue) {
			return new LifecareRead<>(emptyValue, true);
		}
	}

	private List<Warning> warnings(final String errandId, final LifecareRead<Optional<DecisionView>> previousDecisionRead,
		final LifecareRead<List<DecisionView>> recoveryClaimsRead, final List<WarningService.WarningInput> inputs) {

		final var unverified = new HashSet<String>();
		if (previousDecisionRead.failed()) {
			unverified.addAll(PREVIOUS_DECISION_TYPES);
		}
		if (recoveryClaimsRead.failed()) {
			unverified.addAll(RECOVERY_CLAIM_TYPES);
		}
		final var proposalWarnings = warningService.reconcileByTypes(errandId, DECISION_PROPOSAL_TYPES, unverified, inputs);
		final var previousDecisionFailure = warningService.reconcileLifecareReadFailure(errandId, SOURCE_KEY_LIFECARE_PREVIOUS_DECISION, previousDecisionRead.failed());
		final var recoveryClaimsFailure = warningService.reconcileLifecareReadFailure(errandId, SOURCE_KEY_LIFECARE_RECOVERY_CLAIMS, recoveryClaimsRead.failed());
		return Stream.of(proposalWarnings, previousDecisionFailure, recoveryClaimsFailure)
			.flatMap(List::stream)
			.sorted(comparing(Warning::getCreated, nullsLast(naturalOrder())))
			.toList();
	}

	private static String explanation(final ProposalBasisService.ProposalBasis basis) {
		if (basis.estimatedAmount().isPresent()) {
			return null;
		}
		return EXPLANATION_NO_NORM;
	}

	private static List<String> reasonOptions(final Optional<String> previousReason, final Optional<String> previousCoApplicantReason) {
		final var options = new LinkedHashSet<>(DEFAULT_REASON_OPTIONS);
		previousReason.ifPresent(options::add);
		previousCoApplicantReason.ifPresent(options::add);
		return List.copyOf(options);
	}

	private static List<WarningService.WarningInput> warningInputs(final Optional<DecisionView> previousDecision, final List<ProposalMapper.PartialRejection> partiallyRejected,
		final List<DecisionView> recoveryClaims) {
		final var inputs = new ArrayList<WarningService.WarningInput>();
		previousDecision.filter(ProposalMapper::isAdvanceOnBenefit)
			.ifPresent(_ -> inputs.add(new WarningService.WarningInput(TYPE_PREVIOUS_DECISION_ADVANCE_ON_BENEFIT, "previous-decision", WARNING_PREVIOUS_DECISION_ADVANCE_ON_BENEFIT)));
		partiallyRejected.forEach(rejection -> inputs.add(new WarningService.WarningInput(TYPE_EXPENSE_PARTIALLY_REJECTED, rejection.sourceKey(),
			WARNING_EXPENSE_PARTIALLY_REJECTED.formatted(rejection.label(), ProposalMapper.plain(rejection.appliedAmount()), ProposalMapper.plain(rejection.rejectedAmount())))));
		recoveryClaims.forEach(claim -> inputs.add(new WarningService.WarningInput(TYPE_RECOVERY_CLAIM, "recovery-claim:" + claim.id(),
			WARNING_RECOVERY_CLAIM.formatted(claim.type(), datePart(claim.date()), recoveryPeriod(claim)))));
		return inputs;
	}

	private static String recoveryPeriod(final DecisionView claim) {
		final var period = Stream.of(datePart(claim.fromDate()), datePart(claim.toDate()))
			.filter(text -> hasText(text))
			.collect(Collectors.joining("–"));
		final var amount = Optional.ofNullable(claim.amount()).map(value -> ProposalMapper.plain(value) + " kronor").orElse("");
		final var parts = Stream.of(period, amount).filter(text -> hasText(text)).toList();
		if (parts.isEmpty()) {
			return "okänd period";
		}
		return String.join(", ", parts);
	}

	private static String datePart(final String value) {
		return Optional.ofNullable(value).filter(text -> text.length() >= 10).map(text -> text.substring(0, 10)).orElse(value);
	}

	// FamilyCare's decision read has no balance, so a claim since repaid or forgiven is shown too.
	private LifecareRead<List<DecisionView>> recoveryClaims(final String municipalityId, final String errandId, final String applicant, final YearMonth applicationMonth) {
		try {
			return LifecareRead.succeeded(lifecareCaseHistoryService.listDecisions(municipalityId, errandId, applicant, applicationMonth.minusMonths(properties.recoveryClaimLookbackMonths()).atDay(1),
				applicationMonth.atEndOfMonth())
				.stream()
				.filter(ProposalMapper::isRecoveryClaim)
				.toList());
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the applicant's återkrav in Lifecare — the decision proposal is computed without them ({})", e.getClass().getSimpleName());
			return LifecareRead.failed(List.of());
		}
	}

	private LifecareRead<Optional<DecisionView>> previousDecision(final String municipalityId, final String errandId, final String applicant, final YearMonth applicationMonth,
		final Optional<Integer> errandServiceId) {
		try {
			return LifecareRead.succeeded(lifecareCaseHistoryService.listDecisions(municipalityId, errandId, applicant, applicationMonth.minusMonths(PREVIOUS_DECISION_LOOKBACK_MONTHS).atDay(1), applicationMonth.atEndOfMonth())
				.stream()
				// Lifecare lists the decisions newest first.
				.filter(decision -> lifecareDecisionFilter.isPreviousDecisionCandidate(decision, errandServiceId))
				.findFirst());
		} catch (final RuntimeException e) {
			LOG.warn("Could not read the previous Lifecare decision — the decision proposal is computed without it ({})", e.getClass().getSimpleName());
			return LifecareRead.failed(Optional.empty());
		}
	}
}
