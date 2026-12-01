package se.sundsvall.caremanagement.process.service;

/**
 * What a process reads at start: party ids and dates, never a personal number.
 *
 * @param applicant        party id of the applicant
 * @param coApplicant      party id of the co-applicant, or null
 * @param applicationMonth the month applied for, {@code yyyy-MM}, or null
 * @param fromDate         first day of the SSBTEK window, ISO date, or null
 * @param toDate           last day of the SSBTEK window, ISO date, or null
 */
public record ProcessStartVariables(String applicant, String coApplicant, String applicationMonth, String fromDate, String toDate) {
}
