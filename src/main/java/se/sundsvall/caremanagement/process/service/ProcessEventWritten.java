package se.sundsvall.caremanagement.process.service;

/**
 * Says that an outbox row was written for an errand, so it can be delivered right after the commit. Carries nothing of
 * the row: the delivery reads the rows again, so the signal may come late, twice or not at all.
 */
public record ProcessEventWritten(String errandId) {
}
