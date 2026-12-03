package se.sundsvall.caremanagement.eventlog.spi;

/**
 * The errand access log, for the SSBTEK reads careM makes through api-service-financial-aid on an errand's behalf.
 * Each read becomes one row with source FINANCIAL_AID, attributed to the caller identity of the current request.
 */
public interface FinancialAidAccessLog {

	/**
	 * Records a read already made. Throws when it cannot be recorded, and the read must then not be served.
	 *
	 * @param municipalityId the municipality
	 * @param namespace      the namespace
	 * @param errandId       the errand the read was made for
	 * @param target         what was read, a stable name
	 * @param description    whose data and which period, in Swedish
	 */
	void recordRead(String municipalityId, String namespace, String errandId, String target, String description);
}
