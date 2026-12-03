package se.sundsvall.caremanagement.eventlog.service;

import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.eventlog.spi.FinancialAidAccessLog;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.support.Identifier;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

@Service
class FinancialAidAccessLogService implements FinancialAidAccessLog {

	private final ErrandEventService errandEventService;

	FinancialAidAccessLogService(final ErrandEventService errandEventService) {
		this.errandEventService = errandEventService;
	}

	@Override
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
