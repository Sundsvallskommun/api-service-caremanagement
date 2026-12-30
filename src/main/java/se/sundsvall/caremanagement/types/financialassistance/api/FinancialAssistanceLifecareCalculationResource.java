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
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormHeaderInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareCalculationSaveRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareCalculationView;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningDraft;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningPreviousCalculation;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningRowInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningTypes;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.ErrandLifecareCalculationService;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.ErrandNormberakningService;
import se.sundsvall.dept44.common.validators.annotation.ValidMunicipalityId;
import se.sundsvall.dept44.common.validators.annotation.ValidUuid;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;

import static java.lang.Boolean.TRUE;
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
@RequestMapping("/{municipalityId}/{namespace}/errands/financial-assistance/{errandId}/lifecare")
@Tag(name = FinancialAssistanceApiTags.LIFECARE, description = FinancialAssistanceApiTags.LIFECARE_DESC)
@ApiResponses(value = {
	@ApiResponse(responseCode = "400", description = "Bad request", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(oneOf = {
		Problem.class, ConstraintViolationProblem.class
	}))),
	@ApiResponse(responseCode = "404", description = "Not Found", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
	@ApiResponse(responseCode = "500", description = "Internal server error", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
	@ApiResponse(responseCode = "502", description = "Bad Gateway", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
})
class FinancialAssistanceLifecareCalculationResource {

	private static final String SECTION_REGEXP = "^(persons|incomes|expenses)$";
	private static final String SECTION_MESSAGE = "must be persons, incomes or expenses";
	private static final String ROW_ID_REGEXP = "^[A-Za-z0-9-]{1,64}$";
	private static final String ROW_ID_MESSAGE = "not a valid row id";

	private final ErrandLifecareCalculationService calculationService;
	private final ErrandNormberakningService normberakningService;

	FinancialAssistanceLifecareCalculationResource(final ErrandLifecareCalculationService calculationService, final ErrandNormberakningService normberakningService) {
		this.calculationService = calculationService;
		this.normberakningService = normberakningService;
	}

	@GetMapping(path = "/calculation", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Read the errand's norm calculation as it stands in Lifecare",
		description = "The Lifecare calculation linked to the errand (lifecareCalculationId) with Lifecare's summary. 204 while none "
			+ "is saved in Lifecare.",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful Operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "204", description = "No calculation saved in Lifecare yet")
		})
	ResponseEntity<LifecareCalculationView> readCalculation(
		@ValidMunicipalityId @PathVariable final String municipalityId,
		@Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@ValidUuid @PathVariable final String errandId) {

		return calculationService.read(municipalityId, namespace, errandId)
			.map(ResponseEntity::ok)
			.orElseGet(() -> noContent().build());
	}

	@PostMapping(path = "/calculation", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Save the errand's norm calculation in Lifecare",
		description = "The first save creates the calculation in Lifecare from the draft and links it to the errand; later saves make "
			+ "Lifecare recalculate and save it. Once saved as final, Lifecare allows no change. 422 when the draft has no "
			+ "period or Lifecare refuses the calculation, with Lifecare's reason. A create that got no answer is never "
			+ "retried: 502 then means check Lifecare before saving again.",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful Operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "409", description = "Conflict", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
			@ApiResponse(responseCode = "422", description = "Unprocessable Content", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<LifecareCalculationView> saveCalculation(
		@ValidMunicipalityId @PathVariable final String municipalityId,
		@Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@ValidUuid @PathVariable final String errandId,
		@Valid @NotNull @RequestBody final LifecareCalculationSaveRequest request) {

		return ok(calculationService.save(municipalityId, namespace, errandId, TRUE.equals(request.getFinalize())));
	}

	@GetMapping(path = "/calculation/pdf", produces = APPLICATION_PDF_VALUE)
	@Operation(summary = "Read the errand's norm calculation as Lifecare prints it (PDF)",
		description = "Lifecare's print of the linked calculation. 404 while none is saved in Lifecare.",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful Operation", content = @Content(mediaType = APPLICATION_PDF_VALUE, schema = @Schema(type = "string", format = "binary")))
		})
	ResponseEntity<byte[]> readCalculationPdf(
		@ValidMunicipalityId @PathVariable final String municipalityId,
		@Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@ValidUuid @PathVariable final String errandId) {

		return ok().header(CONTENT_TYPE, APPLICATION_PDF_VALUE).body(calculationService.pdf(municipalityId, namespace, errandId));
	}

	@GetMapping(path = "/normberakning/previous", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Read the calculation preceding the errand's own period from Lifecare",
		description = "The applicant's Lifecare calculation with the latest period before the errand's own month, preferring a final "
			+ "one. Members are returned without personal numbers. 204 when there is none.",
		responses = {
			@ApiResponse(responseCode = "200", description = "Successful Operation", useReturnTypeSchema = true),
			@ApiResponse(responseCode = "204", description = "No previous calculation")
		})
	ResponseEntity<NormberakningPreviousCalculation> readPreviousCalculation(
		@ValidMunicipalityId @PathVariable final String municipalityId,
		@Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@ValidUuid @PathVariable final String errandId) {

		return calculationService.readPrevious(municipalityId, namespace, errandId)
			.map(ResponseEntity::ok)
			.orElseGet(() -> noContent().build());
	}

	@GetMapping(path = "/normberakning", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Read the rows of the norm calculation tab",
		description = "The draft (source CAREM, persons with their personal numbers) until the calculation is saved in Lifecare, and "
			+ "Lifecare's calculation (source LIFECARE) after that. 404 when neither exists.",
		responses = @ApiResponse(responseCode = "200", description = "Successful Operation", useReturnTypeSchema = true))
	ResponseEntity<NormberakningDraft> readNormberakning(
		@ValidMunicipalityId @PathVariable final String municipalityId,
		@Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@ValidUuid @PathVariable final String errandId) {

		return ok(normberakningService.readDraft(municipalityId, namespace, errandId));
	}

	@GetMapping(path = "/normberakning/types", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Read the norms, income and cost types a new row can have",
		description = "Lifecare's own catalogues once the calculation is saved there; before that, this service's catalogue with "
			+ "Lifecare's norms for the service.",
		responses = @ApiResponse(responseCode = "200", description = "Successful Operation", useReturnTypeSchema = true))
	ResponseEntity<NormberakningTypes> readNormberakningTypes(
		@ValidMunicipalityId @PathVariable final String municipalityId,
		@Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@ValidUuid @PathVariable final String errandId) {

		return ok(normberakningService.types(municipalityId, namespace, errandId));
	}

	@PatchMapping(path = "/normberakning/header", consumes = APPLICATION_JSON_VALUE)
	@Operation(summary = "Change the norm calculation header",
		description = "In the draft: norm, dates and household size. In Lifecare: the norm and the custom household size, which "
			+ "Lifecare keeps for the household's coming calculations; a change of period is refused with 422.",
		responses = {
			@ApiResponse(responseCode = "204", description = "Successful Operation"),
			@ApiResponse(responseCode = "422", description = "Unprocessable Content", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<Void> updateNormberakningHeader(
		@ValidMunicipalityId @PathVariable final String municipalityId,
		@Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@ValidUuid @PathVariable final String errandId,
		@Valid @NotNull @RequestBody final NormHeaderInput input) {

		normberakningService.updateHeader(municipalityId, namespace, errandId, input);
		return noContent().build();
	}

	@PostMapping(path = "/normberakning/{section}", consumes = APPLICATION_JSON_VALUE)
	@Operation(summary = "Add a caseworker row to a norm calculation section",
		description = "In the draft, any section. In Lifecare, an income by its type name (a type already on the calculation is "
			+ "refused) or an expense or other living cost by Lifecare code; persons are added in Lifecare itself (422).",
		responses = {
			@ApiResponse(responseCode = "204", description = "Successful Operation"),
			@ApiResponse(responseCode = "422", description = "Unprocessable Content", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<Void> addNormberakningRow(
		@ValidMunicipalityId @PathVariable final String municipalityId,
		@Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@ValidUuid @PathVariable final String errandId,
		@Parameter(description = "The section", schema = @Schema(allowableValues = {
			"persons", "incomes", "expenses"
		})) @Pattern(regexp = SECTION_REGEXP, message = SECTION_MESSAGE) @PathVariable final String section,
		@Valid @NotNull @RequestBody final NormberakningRowInput input) {

		normberakningService.addRow(municipalityId, namespace, errandId, section, input);
		return noContent().build();
	}

	@PatchMapping(path = "/normberakning/{section}/{rowId}", consumes = APPLICATION_JSON_VALUE)
	@Operation(summary = "Set the caseworker's values on a norm calculation row",
		description = "rowId is the draft's row id, or the row id Lifecare gives: the income type id, the expense id (E-3, S-7, "
			+ "E-3-2) or the member's key. Changing a member's days or norm interval makes Lifecare recalculate its amount.",
		responses = {
			@ApiResponse(responseCode = "204", description = "Successful Operation"),
			@ApiResponse(responseCode = "422", description = "Unprocessable Content", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<Void> updateNormberakningRow(
		@ValidMunicipalityId @PathVariable final String municipalityId,
		@Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@ValidUuid @PathVariable final String errandId,
		@Parameter(description = "The section", schema = @Schema(allowableValues = {
			"persons", "incomes", "expenses"
		})) @Pattern(regexp = SECTION_REGEXP, message = SECTION_MESSAGE) @PathVariable final String section,
		@Parameter(description = "The row") @Pattern(regexp = ROW_ID_REGEXP, message = ROW_ID_MESSAGE) @PathVariable final String rowId,
		@Valid @NotNull @RequestBody final NormberakningRowInput input) {

		normberakningService.updateRow(municipalityId, namespace, errandId, section, rowId, input);
		return noContent().build();
	}

	@DeleteMapping(path = "/normberakning/{section}/{rowId}")
	@Operation(summary = "Remove a norm calculation row",
		description = "A soft delete in the draft; in Lifecare the row's amounts are set to 0 and Lifecare drops it. Members cannot "
			+ "be removed from a Lifecare calculation (422).",
		responses = {
			@ApiResponse(responseCode = "204", description = "Successful Operation"),
			@ApiResponse(responseCode = "422", description = "Unprocessable Content", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<Void> deleteNormberakningRow(
		@ValidMunicipalityId @PathVariable final String municipalityId,
		@Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@ValidUuid @PathVariable final String errandId,
		@Parameter(description = "The section", schema = @Schema(allowableValues = {
			"persons", "incomes", "expenses"
		})) @Pattern(regexp = SECTION_REGEXP, message = SECTION_MESSAGE) @PathVariable final String section,
		@Parameter(description = "The row") @Pattern(regexp = ROW_ID_REGEXP, message = ROW_ID_MESSAGE) @PathVariable final String rowId) {

		normberakningService.deleteRow(municipalityId, namespace, errandId, section, rowId);
		return noContent().build();
	}

	@PostMapping(path = "/normberakning/{section}/{rowId}/restore")
	@Operation(summary = "Restore a soft-deleted row of the draft",
		description = "Draft only: a Lifecare calculation has no soft delete (422).",
		responses = {
			@ApiResponse(responseCode = "204", description = "Successful Operation"),
			@ApiResponse(responseCode = "422", description = "Unprocessable Content", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
		})
	ResponseEntity<Void> restoreNormberakningRow(
		@ValidMunicipalityId @PathVariable final String municipalityId,
		@Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@ValidUuid @PathVariable final String errandId,
		@Parameter(description = "The section", schema = @Schema(allowableValues = {
			"persons", "incomes", "expenses"
		})) @Pattern(regexp = SECTION_REGEXP, message = SECTION_MESSAGE) @PathVariable final String section,
		@Parameter(description = "The row") @Pattern(regexp = ROW_ID_REGEXP, message = ROW_ID_MESSAGE) @PathVariable final String rowId) {

		normberakningService.restoreRow(municipalityId, namespace, errandId, section, rowId);
		return noContent().build();
	}
}
