package se.sundsvall.caremanagement.types.financialassistance.service;

import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.lifecare.service.model.DecisionView;

import static org.springframework.util.StringUtils.hasText;

@Component
public class LifecareDecisionFilter {

	private final Set<Integer> serviceIds;

	LifecareDecisionFilter(@Value("${financial-assistance.lifecare.decision-service-ids:2}") final Set<Integer> serviceIds) {
		this.serviceIds = Set.copyOf(serviceIds);
	}

	// FamilyCare answers with every IFO decision on the person. The service id is a Lifecare catalogue id, so it is
	// configured per environment; the decision type text is a free catalogue name and is not matched on.
	public boolean isFinancialAssistance(final DecisionView decision) {
		return decision.serviceId() != null && serviceIds.contains(decision.serviceId());
	}

	public boolean isPreviousDecisionCandidate(final DecisionView decision, final Optional<Integer> errandServiceId) {
		// The investigation decision is made in the same Lifecare service, but carries no period, reason or amount.
		if (!hasText(decision.fromDate())) {
			return false;
		}
		// A decision's ServiceId is the person's own Lifecare service, so the errand's decides once it is known.
		return errandServiceId
			.map(serviceId -> serviceId.equals(decision.serviceId()))
			.orElseGet(() -> isFinancialAssistance(decision));
	}
}
