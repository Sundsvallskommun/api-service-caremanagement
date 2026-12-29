package se.sundsvall.caremanagement.errandtypes.api.model;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "An allowed status for an errand type — the stored code plus its human-readable label.")
public record StatusDefinition(
	@Schema(description = "The status code stored on the errand", examples = "UNDER_REVIEW") String code,
	@Schema(description = "Human-readable label for the status", examples = "Under utredning") String displayName) {

	public StatusDefinition {
		if (code == null || code.isBlank()) {
			throw new IllegalArgumentException("code must not be blank");
		}
	}
}
