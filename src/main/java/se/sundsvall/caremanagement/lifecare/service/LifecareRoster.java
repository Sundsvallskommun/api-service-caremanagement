package se.sundsvall.caremanagement.lifecare.service;

import java.util.List;

// coApplicant is a partyId when the decision flagged a person, otherwise FamilyCare's free-text co-applicant name.
public record LifecareRoster(String applicant, String coApplicant, List<Member> members) {

	public record Member(String partyId, String name) {
	}
}
