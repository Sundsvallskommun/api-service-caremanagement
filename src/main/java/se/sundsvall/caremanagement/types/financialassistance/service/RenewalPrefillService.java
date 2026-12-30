package se.sundsvall.caremanagement.types.financialassistance.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.lifecare.service.LifecareCaseService;
import se.sundsvall.caremanagement.lifecare.service.LifecareRoster;
import se.sundsvall.caremanagement.types.financialassistance.api.model.PrefilledChild;
import se.sundsvall.caremanagement.types.financialassistance.api.model.RenewalPrefill;
import se.sundsvall.dept44.problem.ThrowableProblem;

@Service
@Transactional(readOnly = true)
public class RenewalPrefillService {

	private final LifecareCaseService lifecareCaseService;

	RenewalPrefillService(final LifecareCaseService lifecareCaseService) {
		this.lifecareCaseService = lifecareCaseService;
	}

	public RenewalPrefill prefill(final String municipalityId, final String partyId) {
		try {
			return toPrefill(lifecareCaseService.latestRoster(municipalityId, null, partyId, LocalDate.now(ZoneId.systemDefault())));
		} catch (final ThrowableProblem e) {
			return empty();
		}
	}

	private static RenewalPrefill toPrefill(final LifecareRoster roster) {
		final var children = roster.members().stream()
			.filter(member -> !isSamePerson(member.partyId(), roster.applicant()))
			.filter(member -> !isSamePerson(member.partyId(), roster.coApplicant()))
			.map(member -> PrefilledChild.create()
				.withPartyId(member.partyId())
				.withName(member.name()))
			.toList();

		return RenewalPrefill.create()
			.withLifecareChecked(true)
			.withChildren(children);
	}

	private static boolean isSamePerson(final String one, final String other) {
		// Unknown is nobody: otherwise a child the integrator could not resolve would match an unresolved applicant and
		// silently drop out of the form.
		return (one != null) && Objects.equals(one, other);
	}

	private static RenewalPrefill empty() {
		return RenewalPrefill.create().withLifecareChecked(false).withChildren(List.of());
	}
}
