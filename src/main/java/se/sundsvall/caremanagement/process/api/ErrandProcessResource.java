package se.sundsvall.caremanagement.process.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import se.sundsvall.caremanagement.process.api.model.ErrandProcess;
import se.sundsvall.caremanagement.process.api.model.ErrandProcessReport;
import se.sundsvall.caremanagement.process.api.model.ProcessActivity;
import se.sundsvall.caremanagement.process.service.ErrandProcessService;
import se.sundsvall.dept44.common.validators.annotation.ValidMunicipalityId;
import se.sundsvall.dept44.common.validators.annotation.ValidUuid;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.violations.ConstraintViolationProblem;

import static org.springframework.http.HttpHeaders.CONTENT_TYPE;
import static org.springframework.http.HttpHeaders.LOCATION;
import static org.springframework.http.MediaType.ALL_VALUE;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE;
import static org.springframework.http.ResponseEntity.accepted;
import static org.springframework.http.ResponseEntity.created;
import static org.springframework.http.ResponseEntity.ok;
import static org.springframework.web.util.UriComponentsBuilder.fromPath;
import static se.sundsvall.caremanagement.Constants.NAMESPACE_REGEXP;
import static se.sundsvall.caremanagement.Constants.NAMESPACE_VALIDATION_MESSAGE;

@RestController
@Validated
@RequestMapping("/{municipalityId}/{namespace}/errands/{errandId}")
@Tag(name = "Errand processes", description = "The process pw-drakel runs for an errand, as pw-drakel reports it")
@ApiResponse(responseCode = "400", description = "Bad request", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(oneOf = {
	Problem.class, ConstraintViolationProblem.class
})))
@ApiResponse(responseCode = "404", description = "Not found", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
@ApiResponse(responseCode = "500", description = "Internal server error", content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
class ErrandProcessResource {

	private final ErrandProcessService processService;

	ErrandProcessResource(final ErrandProcessService processService) {
		this.processService = processService;
	}

	@PutMapping(path = "/processes/{processInstanceId}", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Report process state", description = """
		Called by pw-drakel: takes the state of a process instance and the activities it performed. Creates the row for the \
		instance on the first report about it (201) and updates it after (200). The sender (X-Sent-By) must be pw-drakel, \
		not an ad account, and processService must be pw-drakel. The first report on an errand without a process \
		instance links the errand to it. errandVersion is accepted but not checked.""", responses = {
		@ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true),
		@ApiResponse(responseCode = "201", description = "Created", headers = @Header(name = LOCATION, schema = @Schema(type = "string")), useReturnTypeSchema = true),
		@ApiResponse(responseCode = "409",
			description = "Conflict - the instance belongs to another errand, runs another process than the errand, or another instance of the errand lives or has completed",
			content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
	})
	ResponseEntity<ErrandProcess> reportProcess(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "namespace", description = "Namespace", example = "MY_NAMESPACE") @Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@Parameter(name = "errandId", description = "Errand id", example = "b82bd8ac-1507-4d9a-958d-369261eecc15") @ValidUuid @PathVariable final String errandId,
		@Parameter(name = "processInstanceId", description = "Process instance id", example = "8f1c2b6e-1f4a-4d61-9a0e-2b7c1f0a5e33") @Size(max = 64) @Pattern(regexp = "\\S+",
			message = "must be an id, without blanks") @PathVariable final String processInstanceId,
		@Valid @NotNull @RequestBody final ErrandProcessReport report) {

		final var result = processService.reportProcess(municipalityId, namespace, errandId, processInstanceId, report);
		if (!result.created()) {
			return ok(result.process());
		}
		return created(fromPath("/{municipalityId}/{namespace}/errands/{errandId}/processes/{processInstanceId}")
			.buildAndExpand(municipalityId, namespace, errandId, processInstanceId).toUri())
			.body(result.process());
	}

	@PostMapping(path = "/processes/retry", produces = ALL_VALUE)
	@Operation(summary = "Start the failed process again", description = """
		Called by a caseworker once the errand's process is reported FAILED, for instance after an incident has been \
		fixed: pw-drakel gives each step that has run out of retries one more attempt. The sender (X-Sent-By) must be an \
		ad account. The request is written to the process event outbox and delivered to pw-drakel after the answer.""", responses = {
		@ApiResponse(responseCode = "202", description = "Accepted", useReturnTypeSchema = true),
		@ApiResponse(responseCode = "403",
			description = "Forbidden - the sender is not an ad account",
			content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class))),
		@ApiResponse(responseCode = "409",
			description = "Conflict - the errand has no process, or its newest process is not reported FAILED",
			content = @Content(mediaType = APPLICATION_PROBLEM_JSON_VALUE, schema = @Schema(implementation = Problem.class)))
	})
	ResponseEntity<Void> retryProcess(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "namespace", description = "Namespace", example = "MY_NAMESPACE") @Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@Parameter(name = "errandId", description = "Errand id", example = "b82bd8ac-1507-4d9a-958d-369261eecc15") @ValidUuid @PathVariable final String errandId) {

		processService.retryProcess(municipalityId, namespace, errandId);
		return accepted().header(CONTENT_TYPE, ALL_VALUE).build();
	}

	@GetMapping(path = "/processes", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Read errand processes", description = "Every process the errand has had, most recent first. An empty list is not an error.", responses = {
		@ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true)
	})
	ResponseEntity<List<ErrandProcess>> readErrandProcesses(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "namespace", description = "Namespace", example = "MY_NAMESPACE") @Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@Parameter(name = "errandId", description = "Errand id", example = "b82bd8ac-1507-4d9a-958d-369261eecc15") @ValidUuid @PathVariable final String errandId) {

		return ok(processService.readProcesses(municipalityId, namespace, errandId));
	}

	@GetMapping(path = "/process-activities", produces = APPLICATION_JSON_VALUE)
	@Operation(summary = "Read errand process activities", description = """
		The process activity log of the errand, optionally narrowed to one process instance. It can be sorted by id, \
		activityType, activityId, activityName, severity, message, errorCode, occurredAt and created; anything else is \
		answered with 400.""", responses = {
		@ApiResponse(responseCode = "200", description = "Successful operation", useReturnTypeSchema = true)
	})
	ResponseEntity<Page<ProcessActivity>> readErrandProcessActivities(
		@Parameter(name = "municipalityId", description = "Municipality id", example = "2281") @ValidMunicipalityId @PathVariable final String municipalityId,
		@Parameter(name = "namespace", description = "Namespace", example = "MY_NAMESPACE") @Pattern(regexp = NAMESPACE_REGEXP, message = NAMESPACE_VALIDATION_MESSAGE) @PathVariable final String namespace,
		@Parameter(name = "errandId", description = "Errand id", example = "b82bd8ac-1507-4d9a-958d-369261eecc15") @ValidUuid @PathVariable final String errandId,
		@Parameter(name = "processInstanceId", description = "Narrows the log to one process instance", example = "8f1c2b6e-1f4a-4d61-9a0e-2b7c1f0a5e33") @RequestParam(
			required = false) final String processInstanceId,
		@PageableDefault(size = 50, sort = "occurredAt", direction = Direction.DESC) @ParameterObject final Pageable pageable) {

		return ok(processService.readProcessActivities(municipalityId, namespace, errandId, processInstanceId, pageable));
	}
}
