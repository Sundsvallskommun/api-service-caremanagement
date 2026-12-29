package se.sundsvall.caremanagement.eventlog.spi;

import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.eventlog.service.ErrandEventService;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.support.Identifier;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

/**
 * The errand access log, for the SSBTEK reads careM makes through api-service-financial-aid on an errand's behalf.
 * Each read becomes one row with source FINANCIAL_AID, attributed to the caller identity of the current request.
 */
@Service
public class FinancialAidAccessLog {

	private final ErrandEventService errandEventService;

	FinancialAidAccessLog(final ErrandEventService errandEventService) {
		this.errandEventService = errandEventService;
	}

	/**
	 * Records a read already made. Throws when it cannot be recorded, and the read must then not be served.
	 *
	 * @param municipalityId the municipality
	 * @param namespace      the namespace
	 * @param errandId       the errand the read was made for
	 * @param target         what was read, a stable name
	 * @param description    whose data and which period, in Swedish
	 */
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
