package se.sundsvall.caremanagement.types.financialassistance.api;

final class FinancialAssistanceApiTags {

	private FinancialAssistanceApiTags() {}

	static final String ERRANDS = "Financial Assistance · Errands";
	static final String ERRANDS_DESC = "Create, read and update financial assistance errands. Create against one of the application-type slugs (financial-assistance-new, -renewal or -supplementary).";
	static final String INTAKE = "Financial Assistance · Intake";
	static final String INTAKE_DESC = "Calls before and at intake: eligibility routing, renewal pre-fill from Lifecare, the income and cost type catalogue, and Lifecare actualisations.";
	static final String CALCULATION = "Financial Assistance · Calculation";
	static final String CALCULATION_DESC = "The daily preparation of the calculation draft, and reads and header edits of the draft.";
	static final String DRAFT_ROWS = "Financial Assistance · Draft rows";
	static final String DRAFT_ROWS_DESC = "Caseworker edits to the income, expense and person rows of the calculation draft: add, edit, soft-delete and restore.";
	static final String WARNINGS = "Financial Assistance · Warnings";
	static final String WARNINGS_DESC = "Income warnings on an errand that a caseworker acknowledges or closes.";
	static final String FINALIZE = "Financial Assistance · Finalize";
	static final String FINALIZE_DESC = "Record the caseworker's decision and resume the process. The decision, payments and calculation are written to Lifecare beforehand through the errand's /lifecare routes.";
	static final String PAYMENT = "Financial Assistance · Payment";
	static final String PAYMENT_DESC = "Read from Lifecare whether the payments of a granted decision have been paid out.";
	static final String PROPOSALS = "Financial Assistance · Proposals";
	static final String PROPOSALS_DESC = "The decision proposal, derived on every read from the calculation draft and the applicant's Lifecare history.";
	static final String SSBTEK = "Financial Assistance · SSBTEK";
	static final String SSBTEK_DESC = "Read a household member's SSBTEK basis live, reduced to the payment fields the caseworker's payment view needs.";
	static final String LIFECARE = "Financial Assistance · Lifecare";
	static final String LIFECARE_DESC = "Read and write the applicant's case in Lifecare on the caseworker's behalf: norm calculation, decision, payments, payees, reminders, journal notes, documents and job stimulus.";
}
