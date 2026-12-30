package se.sundsvall.caremanagement.process.service;

// Party ids and dates only: a personal number is never a process variable.
public record ProcessStartVariables(String applicant, String coApplicant, String applicationMonth, String fromDate, String toDate) {
}
