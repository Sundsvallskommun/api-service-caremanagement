package se.sundsvall.caremanagement.process.integration.pwdrakel;

import generated.se.sundsvall.pwdrakel.ErrandEvent;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static java.util.Optional.ofNullable;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

@Component
public class PwDrakelIntegration {

	private static final Logger LOG = LoggerFactory.getLogger(PwDrakelIntegration.class);

	private static final Set<Integer> REFUSED_FOR_GOOD = Set.of(BAD_REQUEST.value(), UNPROCESSABLE_CONTENT.value());

	private final PwDrakelClient client;

	PwDrakelIntegration(final PwDrakelClient client) {
		this.client = client;
	}

	public void sendErrandEvent(final String municipalityId, final String namespace, final ErrandEvent errandEvent) {
		try {
			client.handleErrandEvent(municipalityId, namespace, errandEvent);
		} catch (final CallNotPermittedException e) {
			throw new PwDrakelUnavailableException(true, e);
		} catch (final ThrowableProblem problem) {
			if (!isRefusedForGood(problem)) {
				throw new PwDrakelUnavailableException(false, isConflict(problem), problem);
			}
			LOG.error("pw-drakel refused {} event {} for errand {} for good ({}), and it is not delivered again: {}",
				errandEvent.getEventSubType(), errandEvent.getEventId(), errandEvent.getErrandId(), problem.getStatus(), sanitizeForLogging(problem.getDetail()));
		} catch (final RuntimeException e) {
			throw new PwDrakelUnavailableException(false, e);
		}
	}

	private static boolean isConflict(final ThrowableProblem problem) {
		return ofNullable(problem.getStatus())
			.map(status -> CONFLICT.value() == status.value())
			.orElse(false);
	}

	private static boolean isRefusedForGood(final ThrowableProblem problem) {
		return ofNullable(problem.getStatus())
			.map(status -> REFUSED_FOR_GOOD.contains(status.value()))
			.orElse(false);
	}
}
