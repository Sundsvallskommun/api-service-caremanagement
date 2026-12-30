package se.sundsvall.caremanagement.shared;

public interface ErrandAccessGuard {

	/** Checks only that the errand exists for the tenant; child queries must still be scoped to the errand. */
	void verifyExistingErrand(String municipalityId, String namespace, String errandId);
}
