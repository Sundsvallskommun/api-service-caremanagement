package se.sundsvall.caremanagement.types.financialassistance.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import se.sundsvall.caremanagement.types.financialassistance.api.model.FinalizeRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.FinalizeResponse;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareFinalizeService;
import se.sundsvall.dept44.common.validators.annotation.ValidMunicipalityId;
import se.sundsvall.dept44.common.validators.annotation.ValidUuid;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;
import se.sundsvall.dept44.support.Identifier;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;
import static org.springframework.http.ResponseEntity.ok;
import static se.sundsvall.caremanagement.Constants.NAMESPACE_REGEXP;
import static se.sundsvall.caremanagement.Constants.NAMESPACE_VALIDATION_MESSAGE;

@RestController
@Validated
@RequestMapping("/{municipalityId}/{namespace}/errands")
@Tag(name = FinancialAssistanceApiTags.FINALIZE, description = FinancialAssistanceApiTags.FINALIZE_DESC)
@ApiResponses(value = {
	@ApiResponse(responseCode = "400", description = "Bad request", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(oneOf = {
		Problem.class, ConstraintViolationProblem.class
	}))),
	@ApiResponse(responseCode = "404", description = "Not found", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
	@ApiResponse(responseCode = "500", description = "Internal server error", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
})
class FinancialAssistanceFinalizeResource {

	private final LifecareFinalizeService finalizeService;

	FinancialAssistanceFinalizeResource(final LifecareFinalizeService finalizeService) {
		this.finalizeService = finalizeService;
	}

	@PostMapping(path = "/financial-assistance/{errandId}/finalize", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Finalize the errand (\"Decide and pay\")",
		description = "Records the caseworker's decision as a PAYMENT decision on the errand, stores the communication channels and "
			+ "household-size flag, and resumes the process with APPROVED (BIFALL, DELAVSLAG) or REJECTED. When decision is "
			+ "left out, the decision linked in Lifecare (lifecareDecisionId) is read and recorded: 400 when none is saved or "
			+ "its decision type cannot be finalized, 422 when it breaks the decision rules. Creates no payments: they are "
			+ "registered in Lifecare beforehand. Requires lifecareDecisionId for every outcome and lifecareCalculationId for "
			+ "BIFALL and DELAVSLAG (409 otherwise); an AVSLAG linked to Lifecare payments is refused with 409. Finalizing on "
			+ "a linked norm calculation removes the calculation draft, whose read then answers 404. Sends nothing to the "
			+ "applicant: the response echoes the communication channels. Requires status AWAITING_DECISION or "
			+ "SUPPLEMENT_REQUESTED and an identified caller (X-Sent-By); a second finalize is refused with 409. The process "
			+ "is notified after the call commits, so the response does not say whether it has moved on.",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful Operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "409",
				description = "Conflict - wrong status, already finalized, no lifecareDecisionId, a granting decision without "
					+ "lifecareCalculationId, or an AVSLAG linked to Lifecare payments",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
			@ApiResponse(responseCode = "422",
				description = "Unprocessable - the decision read from Lifecare breaks the decision rules",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
			@ApiResponse(responseCode = "502",
				description = "Bad Gateway - Lifecare could not be read",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<FinalizeResponse> finalizeErrand(
		@ValidMunicipalityId @PathVariable final String municipalityId,
		@Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@ValidUuid @PathVariable final String errandId,
		@Valid @NotNull @RequestBody final FinalizeRequest request) {

		// The decider comes from X-Sent-By, not the body, so a client cannot spoof it.
		final var decidedBy = Optional.ofNullable(Identifier.get()).map(Identifier::getValue).orElse(null);
		return ok(finalizeService.finalizeErrand(municipalityId, namespace, errandId, request, decidedBy));
	}
}
