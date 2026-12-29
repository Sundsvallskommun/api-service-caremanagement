package se.sundsvall.caremanagement.eventlog.spi;

import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.eventlog.service.ErrandEventService;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.support.Identifier;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Service
public class FinancialAidAccessLog {

	private final ErrandEventService errandEventService;

	FinancialAidAccessLog(final ErrandEventService errandEventService) {
		this.errandEventService = errandEventService;
	}

	public void recordRead(final String municipalityId, final String namespace, final String errandId, final String target, final String description) {
		errandEventService.recordFinancialAidRead(municipalityId, namespace, errandId, caller(), target, description);
	}

	private static Identifier caller() {
		final var identifier = Identifier.get();
		if (identifier == null) {
			throw Problem.valueOf(BAD_REQUEST, "Missing or malformed required header '" + Identifier.HEADER_NAME + "'");
		}
		return identifier;
	}
}
