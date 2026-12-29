package se.sundsvall.caremanagement.lifecare.service.mapper;

import generated.se.sundsvall.lifecareintegrator.ActualisationReference;
import generated.se.sundsvall.lifecareintegrator.CalculationIncomeRequest;
import generated.se.sundsvall.lifecareintegrator.CalculationProposal;
import generated.se.sundsvall.lifecareintegrator.CreateCalculationRequest;
import generated.se.sundsvall.lifecareintegrator.Norm;
import generated.se.sundsvall.lifecareintegrator.ProposalCase;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationHeader;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationSections;

import static java.util.Optional.ofNullable;
import static se.sundsvall.caremanagement.lifecare.service.mapper.MapperUtil.normalize;

public final class CalculationAssembler {

	private CalculationAssembler() {}

	public static CreateCalculationRequest assemble(
		final String applicantPartyId,
		final CalculationProposal proposal,
		final List<CalculationIncomeRequest> calculationIncomes,
		final YearMonth applicationMonth,
		final List<String> normNames) {

		final var monthStart = applicationMonth.atDay(1);
		final var body = new CreateCalculationRequest()
			.partyId(applicantPartyId)
			.calculationDate(monthStart)
			.calculationFromDate(monthStart)
			.calculationToDate(applicationMonth.atEndOfMonth())
			.incomes(ofNullable(calculationIncomes).orElseGet(List::of));

		ofNullable(proposal).ifPresent(p -> {
			normIdForMonth(p, monthStart, normNames).ifPresent(body::normId);
			mandatoryActualisationId(p).ifPresent(body::actualisationId);
		});

		return body;
	}

	public static CreateCalculationRequest assemble(
		final String applicantPartyId,
		final CalculationProposal proposal,
		final CalculationSections sections,
		final YearMonth applicationMonth,
		final List<String> normNames) {

		final var body = assemble(applicantPartyId, proposal, sections.incomes(), applicationMonth, normNames);
		ofNullable(sections.expenses()).ifPresent(body::expenses);
		ofNullable(sections.specialExpenses()).ifPresent(body::specialExpenses);
		ofNullable(sections.persons()).ifPresent(body::persons);
		ofNullable(sections.header()).ifPresent(h -> {
			applyHeader(body, h);
			offeredServiceId(proposal, h.serviceId()).ifPresent(body::serviceId);
		});
		applyHouseholdSize(body);
		return body;
	}

	// Left unset, FamilyCare stores household size 0 and computes no common household costs, so the number of persons
	// posted is sent, as Lifecare's own web app does.
	private static void applyHouseholdSize(final CreateCalculationRequest body) {
		final var members = ofNullable(body.getPersons()).map(List::size).orElse(0);
		if (members == 0) {
			return;
		}
		if (body.getHasCustomHouseholdSize() == null) {
			body.hasCustomHouseholdSize(false);
		}
		if (body.getHouseholdSize() == null || !Boolean.TRUE.equals(body.getHasCustomHouseholdSize())) {
			body.householdSize(members);
		}
	}

	private static void applyHeader(final CreateCalculationRequest body, final CalculationHeader header) {
		ofNullable(header.normId()).ifPresent(body::normId);
		ofNullable(header.calculationFromDate()).ifPresent(body::calculationFromDate);
		ofNullable(header.calculationToDate()).ifPresent(body::calculationToDate);
		ofNullable(header.calculationDate()).ifPresent(body::calculationDate);
		ofNullable(header.hasCustomHouseholdSize()).ifPresent(body::hasCustomHouseholdSize);
		ofNullable(header.householdSize()).ifPresent(body::householdSize);
	}

	public static Optional<Integer> selectNormId(final CalculationProposal proposal, final YearMonth applicationMonth,
		final List<String> normNames) {
		return ofNullable(proposal).flatMap(p -> normIdForMonth(p, applicationMonth.atDay(1), normNames));
	}

	// Strict, with no fallback to the first covering norm: several norms cover every month, so that is a coin toss.
	public static Optional<Integer> matchingNormId(final CalculationProposal proposal, final YearMonth applicationMonth,
		final List<String> normNames) {
		final var monthStart = applicationMonth.atDay(1);
		final var wanted = ofNullable(normNames).orElseGet(List::of).stream()
			.filter(StringUtils::hasText)
			.toList();
		if ((proposal == null) || wanted.isEmpty()) {
			return Optional.empty();
		}
		return ofNullable(proposal.getNorms()).orElseGet(List::of).stream()
			.filter(norm -> covers(norm, monthStart))
			.filter(norm -> matchesAnyLabel(norm, wanted))
			.map(Norm::getId)
			.filter(Objects::nonNull)
			.findFirst();
	}

	// The proposal lists every open service the person has across social services, so none is taken from it, only the
	// errand's own when offered. FamilyCare refuses a calculation linked to both a service and an investigation.
	private static Optional<Integer> offeredServiceId(final CalculationProposal proposal, final Integer serviceId) {
		return ofNullable(serviceId).filter(id -> ofNullable(proposal)
			.map(CalculationProposal::getServices).orElseGet(List::of).stream()
			.map(ProposalCase::getId)
			.anyMatch(id::equals));
	}

	// Several norms (Riksnorm, Matnorm, ...) cover the same month, so the window alone does not choose; Matnorm has
	// no row for a single-person household. Names match as a prefix: catalogue names carry the year ("Riksnorm 2026").
	private static Optional<Integer> normIdForMonth(final CalculationProposal proposal, final LocalDate monthStart,
		final List<String> normNames) {

		final var norms = ofNullable(proposal.getNorms()).orElseGet(List::of);
		final var covering = norms.stream().filter(norm -> covers(norm, monthStart)).toList();
		final var wanted = ofNullable(normNames).orElseGet(List::of).stream()
			.filter(StringUtils::hasText)
			.toList();

		return covering.stream()
			.filter(norm -> matchesAnyLabel(norm, wanted))
			.map(Norm::getId)
			.filter(Objects::nonNull)
			.findFirst()
			.or(() -> covering.stream()
				.map(Norm::getId)
				.filter(Objects::nonNull)
				.findFirst())
			.or(() -> norms.stream()
				.map(Norm::getId)
				.filter(Objects::nonNull)
				.findFirst());
	}

	private static boolean matchesAnyLabel(final Norm norm, final List<String> labels) {
		final var name = normalize(norm.getName());
		return labels.stream().map(MapperUtil::normalize).anyMatch(label -> !label.isEmpty() && name.startsWith(label));
	}

	private static Optional<Integer> mandatoryActualisationId(final CalculationProposal proposal) {
		if (!Boolean.TRUE.equals(proposal.getActualisationMandatory())) {
			return Optional.empty();
		}
		return ofNullable(proposal.getActualisations()).orElseGet(List::of).stream()
			.map(ActualisationReference::getId)
			.filter(Objects::nonNull)
			.findFirst();
	}

	private static boolean covers(final Norm norm, final LocalDate date) {
		final var from = norm.getValidFrom();
		final var to = norm.getValidTo();
		final var notBeforeFrom = (from == null) || !date.isBefore(from);
		final var notAfterTo = (to == null) || !date.isAfter(to);
		return notBeforeFrom && notAfterTo;
	}
}
