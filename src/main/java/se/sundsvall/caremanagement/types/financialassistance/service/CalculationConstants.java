package se.sundsvall.caremanagement.types.financialassistance.service;

public final class CalculationConstants {

	private CalculationConstants() {}

	public static final String ORIGIN_SYSTEM = "SYSTEM";
	public static final String ORIGIN_CASEWORKER = "CASEWORKER";
	public static final String ORIGIN_APPLICATION = "APPLICATION";

	public static final String RECIPIENT_APPLICANT = "APPLICANT";
	public static final String RECIPIENT_CO_APPLICANT = "CO_APPLICANT";

	public static final String ROLE_APPLICANT = "APPLICANT";
	public static final String ROLE_CO_APPLICANT = "CO_APPLICANT";
	public static final String ROLE_CHILD = "CHILD";
	public static final String ROLE_VISITATION_CHILD = "VISITATION_CHILD";

	// The FamilyCare array a cost posts to: EXPENSE → CalculationExpenses, SPECIAL_EXPENSE → CalculationSpecialExpenses.
	public static final String BUCKET_EXPENSE = "EXPENSE";
	public static final String BUCKET_SPECIAL_EXPENSE = "SPECIAL_EXPENSE";
}
