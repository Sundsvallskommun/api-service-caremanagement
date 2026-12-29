package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import java.util.List;
import java.util.Optional;
import se.sundsvall.dept44.problem.Problem;

import static org.springframework.http.HttpStatus.CONFLICT;

public record LifecareErrand(String municipalityId, String namespace, String errandId, Integer serviceId, Integer calculationId, Integer decisionId,
	List<String> paymentIds, Integer periodYear, Integer periodMonth) {

	public LifecareErrand {
		paymentIds = Optional.ofNullable(paymentIds).map(List::copyOf).orElse(List.of());
	}

	public int requireServiceId() {
		return Optional.ofNullable(serviceId)
			.orElseThrow(() -> Problem.valueOf(CONFLICT, "The errand has no Lifecare insats yet - it has to be opened in Lifecare first"));
	}

	public Optional<Integer> calculation() {
		return Optional.ofNullable(calculationId);
	}

	public Optional<Integer> decision() {
		return Optional.ofNullable(decisionId);
	}

	public Optional<String> applicationMonth() {
		if (periodYear == null || periodMonth == null || periodYear == 0 || periodMonth == 0) {
			return Optional.empty();
		}
		return Optional.of("%d-%02d".formatted(periodYear, periodMonth));
	}
}
