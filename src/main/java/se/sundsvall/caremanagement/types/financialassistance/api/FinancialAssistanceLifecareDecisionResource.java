package se.sundsvall.caremanagement.types.financialassistance.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionReason;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionSaveRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionType;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionView;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareDecisionService;
import se.sundsvall.dept44.common.validators.annotation.ValidMunicipalityId;
import se.sundsvall.dept44.common.validators.annotation.ValidUuid;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;

import static org.springframework.http.HttpHeaders.CONTENT_TYPE;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PDF_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;
import static org.springframework.http.ResponseEntity.noContent;
import static org.springframework.http.ResponseEntity.ok;
import static se.sundsvall.caremanagement.Constants.NAMESPACE_REGEXP;
import static se.sundsvall.caremanagement.Constants.NAMESPACE_VALIDATION_MESSAGE;

@RestController
@Validated
@RequestMapping("/{municipalityId}/{namespace}/errands/financial-assistance")
@Tag(name = FinancialAssistanceApiTags.LIFECARE, description = FinancialAssistanceApiTags.LIFECARE_DESC)
@ApiResponses(value = {
	@ApiResponse(responseCode = "400", description = "Bad request", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(oneOf = {
		Problem.class, ConstraintViolationProblem.class
	}))),
	@ApiResponse(responseCode = "500", description = "Internal server error", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
	@ApiResponse(responseCode = "502",
		description = "Bad Gateway - Lifecare could not be reached or answered with an error",
		content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE,
			schema = @Schema(
				implementation = Problem.class)))
})
class FinancialAssistanceLifecareDecisionResource {

	private final LifecareDecisionService service;

	FinancialAssistanceLifecareDecisionResource(final LifecareDecisionService service) {
		this.service = service;
	}

	@GetMapping(path = "/{errandId}/lifecare/decision", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Read the errand's decision as it stands in Lifecare",
		description = "The Lifecare decision linked to the errand (lifecareDecisionId). 204 while none has been saved.",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful Operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "204", description = "No decision saved in Lifecare yet"),
			@ApiResponse(responseCode = "404", description = "Not Found", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<LifecareDecisionView> readDecision(
		@Parameter(name = "municipalityId", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "namespace", example = "FINANCIAL_ASSISTANCE") @Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@Parameter(name = "errandId") @ValidUuid @PathVariable final String errandId) {

		return service.read(municipalityId, namespace, errandId)
			.map(ResponseEntity::ok)
			.orElseGet(() -> noContent().build());
	}

	@PutMapping(path = "/{errandId}/lifecare/decision", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Save the errand's decision in Lifecare - created the first time, changed after that",
		description = "The first save registers the decision in Lifecare and links it to the errand (lifecareDecisionId); later saves "
			+ "change that decision. With a linked norm calculation, a first save is registered with it. An omitted amount is "
			+ "0. The decision maker is the caller (X-Sent-By), who must be one of Lifecare's decision makers for the "
			+ "service. 422 with Lifecare's reason when the decision cannot be saved, e.g. an inactive decision type, a "
			+ "missing co-applicant reason, a missing required period, a locked decision or a changed decision type. 502 when "
			+ "Lifecare did not answer the create (check Lifecare before saving again) or when the decision was created but "
			+ "could not be linked to the errand (do not save again). Answers with the decision as it stands in Lifecare.",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful Operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "404", description = "Not Found", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
			@ApiResponse(responseCode = "409",
				description = "Conflict - the errand has no Lifecare service yet, or another decision was linked to it first",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE,
					schema = @Schema(
						implementation = Problem.class))),
			@ApiResponse(responseCode = "422",
				description = "Unprocessable - the decision cannot be saved as it stands",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE,
					schema = @Schema(
						implementation = Problem.class)))
		})
	ResponseEntity<LifecareDecisionView> saveDecision(
		@Parameter(name = "municipalityId", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "namespace", example = "FINANCIAL_ASSISTANCE") @Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@Parameter(name = "errandId") @ValidUuid @PathVariable final String errandId,
		@Valid @NotNull @RequestBody final LifecareDecisionSaveRequest request) {

		return ok(service.save(municipalityId, namespace, errandId, request));
	}

	@GetMapping(path = "/{errandId}/lifecare/decision/types", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "List the decision types the errand's Lifecare service offers",
		description = "The active decision types of the errand's service, in Lifecare's order, each with its outcome (BIFALL or "
			+ "AVSLAG; absent for a type that cannot be registered here).",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful Operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "404", description = "Not Found", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
			@ApiResponse(responseCode = "409",
				description = "Conflict - the errand has no Lifecare service yet",
				content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE,
					schema = @Schema(
						implementation = Problem.class)))
		})
	ResponseEntity<List<LifecareDecisionType>> readDecisionTypes(
		@Parameter(name = "municipalityId", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "namespace", example = "FINANCIAL_ASSISTANCE") @Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@Parameter(name = "errandId") @ValidUuid @PathVariable final String errandId) {

		return ok(service.types(municipalityId, namespace, errandId));
	}

	@GetMapping(path = "/lifecare/decision-types/{decisionCode}/reasons", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "List the reasons a decision of a Lifecare decision type can carry",
		description = "Lifecare's reasons for the decision type, flattened, each with the heading it sits under. Not errand-scoped: "
			+ "the catalogue belongs to the decision type.",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful Operation", useReturnTypeSchema = true)
		})
	ResponseEntity<List<LifecareDecisionReason>> readDecisionReasons(
		@Parameter(name = "municipalityId", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "namespace", example = "FINANCIAL_ASSISTANCE") @Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@Parameter(name = "decisionCode", description = "Lifecare's decision type code", example = "153") @Positive @PathVariable final Integer decisionCode) {

		return ok(service.reasons(municipalityId, decisionCode));
	}

	@GetMapping(path = "/{errandId}/lifecare/decision/pdf", produces = APPLICATION_PDF_VALUE)
	@Operation(summary = "Read the errand's decision as Lifecare prints it (PDF)",
		description = "The linked decision rendered by Lifecare's decision print template, for preview and for sending to the "
			+ "applicant. 404 while no decision is saved in Lifecare.",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful Operation", content = @Content(mediaType = APPLICATION_PDF_VALUE, schema = @Schema(type = "string", format = "binary"))),
			@ApiResponse(responseCode = "404", description = "Not Found", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<byte[]> readDecisionPdf(
		@Parameter(name = "municipalityId", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "namespace", example = "FINANCIAL_ASSISTANCE") @Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@Parameter(name = "errandId") @ValidUuid @PathVariable final String errandId) {

		return ok().header(CONTENT_TYPE, APPLICATION_PDF_VALUE).body(service.pdf(municipalityId, namespace, errandId));
	}
}
