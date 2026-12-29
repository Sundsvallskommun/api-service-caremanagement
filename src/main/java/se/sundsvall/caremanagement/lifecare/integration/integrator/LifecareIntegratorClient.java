package se.sundsvall.caremanagement.lifecare.integration.integrator;

import generated.se.sundsvall.lifecareintegrator.ActualisationProposal;
import generated.se.sundsvall.lifecareintegrator.CalculationProposal;
import generated.se.sundsvall.lifecareintegrator.CreateCalculationRequest;
import generated.se.sundsvall.lifecareintegrator.CreateResponse;
import generated.se.sundsvall.lifecareintegrator.DecisionReasonsResponse;
import generated.se.sundsvall.lifecareintegrator.DecisionRequest;
import generated.se.sundsvall.lifecareintegrator.DecisionTypesResponse;
import generated.se.sundsvall.lifecareintegrator.DecisionsResponse;
import generated.se.sundsvall.lifecareintegrator.PagedActualisationResponse;
import generated.se.sundsvall.lifecareintegrator.PagedCalculationResponse;
import generated.se.sundsvall.lifecareintegrator.PagedDocumentResponse;
import generated.se.sundsvall.lifecareintegrator.PagedPaymentResponse;
import generated.se.sundsvall.lifecareintegrator.PaymentOptions;
import generated.se.sundsvall.lifecareintegrator.Person;
import generated.se.sundsvall.lifecareintegrator.RegisterPaymentRequest;
import generated.se.sundsvall.lifecareintegrator.RegisteredPaymentsResponse;
import generated.se.sundsvall.lifecareintegrator.SavedDecision;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.time.LocalDate;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
import se.sundsvall.dept44.support.Identifier;
import tools.jackson.databind.JsonNode;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static org.springframework.http.MediaType.APPLICATION_PDF_VALUE;
import static org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE;
import static se.sundsvall.caremanagement.lifecare.integration.integrator.configuration.LifecareIntegratorConfiguration.CLIENT_ID;
import static se.sundsvall.caremanagement.lifecare.integration.integrator.configuration.LifecareIntegratorConfiguration.REFERENCE_HEADER;

/**
 * Everything careM reads and writes in Lifecare, through {@code api-service-lifecare-integrator}: one client, so one
 * circuit breaker and one way of reading the integrator's errors. The FamilyCare reads are keyed on {@code partyId},
 * since the integrator refuses to take or return a personal identity number, and their periods are plain
 * {@link LocalDate}s.
 */
@FeignClient(name = CLIENT_ID, url = "${integration.lifecare-integrator.url}", configuration = se.sundsvall.caremanagement.lifecare.integration.integrator.configuration.LifecareIntegratorConfiguration.class)
@CircuitBreaker(name = CLIENT_ID)
public interface LifecareIntegratorClient {

	@GetMapping(path = "/{municipalityId}/person", produces = APPLICATION_JSON_VALUE)
	Person getPerson(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestParam final String partyId);

	@GetMapping(path = "/{municipalityId}/calculations", produces = APPLICATION_JSON_VALUE)
	PagedCalculationResponse getCalculations(
		@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestParam final String partyId,
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate from,
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate to);

	@GetMapping(path = "/{municipalityId}/calculations/proposal", produces = APPLICATION_JSON_VALUE)
	CalculationProposal getCalculationProposal(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestParam final String partyId);

	@GetMapping(path = "/{municipalityId}/decisions", produces = APPLICATION_JSON_VALUE)
	DecisionsResponse getDecisions(
		@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestParam final String partyId,
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate from,
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate to);

	@GetMapping(path = "/{municipalityId}/payments", produces = APPLICATION_JSON_VALUE)
	PagedPaymentResponse getPayments(
		@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestParam final String partyId,
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate from,
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate to);

	@GetMapping(path = "/{municipalityId}/actualisations", produces = APPLICATION_JSON_VALUE)
	PagedActualisationResponse getActualisations(
		@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestParam final String partyId,
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate from,
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate to);

	@GetMapping(path = "/{municipalityId}/documents", produces = APPLICATION_JSON_VALUE)
	PagedDocumentResponse getDocuments(
		@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestParam final String partyId,
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate from,
		@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) final LocalDate to);

	@GetMapping(path = "/{municipalityId}/documents/{documentId}/content", produces = APPLICATION_PDF_VALUE)
	byte[] getDocumentContent(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final String documentId);

	@GetMapping(path = "/{municipalityId}/actualisations/proposal", produces = APPLICATION_JSON_VALUE)
	ActualisationProposal getActualisationProposal(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME,
		required = false) final String sentBy, @RequestParam final String partyId);

	// ---- Writes ------------------------------------------------------------------------------------------------------
	//
	// These two write into Lifecare. The integrator answers 201 with the created id for the create and 204 for
	// the upload.

	@PostMapping(path = "/{municipalityId}/calculations", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	CreateResponse createCalculation(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestBody final CreateCalculationRequest body);

	/**
	 * The part names are the integrator's own ({@code documentType}, {@code senderType}, {@code title},
	 * {@code senderName}, {@code file}) — not FamilyCare's capitalised {@code InsertDocumentType} / {@code Content}.
	 */
	@PostMapping(path = "/{municipalityId}/actualisations/{actualisationId}/attachments", consumes = MULTIPART_FORM_DATA_VALUE)
	void addActualisationAttachment(
		@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final Integer actualisationId,
		@RequestPart("documentType") final String documentType,
		@RequestPart("senderType") final String senderType,
		@RequestPart(value = "title", required = false) final String title,
		@RequestPart(value = "senderName", required = false) final String senderName,
		@RequestPart("file") final MultipartFile file);

	@GetMapping(path = "/{municipalityId}/family-care/services/{serviceId}/payments/options", produces = APPLICATION_JSON_VALUE)
	PaymentOptions getPaymentOptions(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId);

	@GetMapping(path = "/{municipalityId}/family-care/services/{serviceId}/payments", produces = APPLICATION_JSON_VALUE)
	RegisteredPaymentsResponse getRegisteredPayments(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME,
		required = false) final String sentBy,
		@PathVariable final int serviceId);

	@PostMapping(path = "/{municipalityId}/family-care/services/{serviceId}/payments", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	CreateResponse registerPayment(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId, @RequestBody final RegisterPaymentRequest body);

	@GetMapping(path = "/{municipalityId}/family-care/services/{serviceId}/decision-types", produces = APPLICATION_JSON_VALUE)
	DecisionTypesResponse getDecisionTypes(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId);

	@GetMapping(path = "/{municipalityId}/family-care/decision-types/{code}/reasons", produces = APPLICATION_JSON_VALUE)
	DecisionReasonsResponse getDecisionTypeReasons(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME,
		required = false) final String sentBy,
		@PathVariable final int code);

	@GetMapping(path = "/{municipalityId}/family-care/decisions/{decisionId}", produces = APPLICATION_JSON_VALUE)
	SavedDecision getSavedDecision(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int decisionId);

	@PostMapping(path = "/{municipalityId}/family-care/services/{serviceId}/decisions", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	CreateResponse registerDecision(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId, @RequestParam(required = false) final Integer calculationId, @RequestBody final DecisionRequest body);

	@PutMapping(path = "/{municipalityId}/family-care/decisions/{decisionId}", consumes = APPLICATION_JSON_VALUE)
	void changeDecision(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int decisionId, @RequestBody final DecisionRequest body);

	// ---- ProfessionalWeb pass-through ------------------------------------------------------------------------------
	//
	// Lifecare's internal api2 surface, which the integrator passes through under /professional-web/. Bodies are
	// Lifecare's own JSON objects.

	@GetMapping(path = "/{municipalityId}/professional-web/services/{serviceId}/reminders", produces = APPLICATION_JSON_VALUE)
	JsonNode listReminders(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId);

	@GetMapping(path = "/{municipalityId}/professional-web/services/{serviceId}/reminders/proposal", produces = APPLICATION_JSON_VALUE)
	JsonNode readReminderProposal(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId);

	@GetMapping(path = "/{municipalityId}/professional-web/reminders/{reminderId}", produces = APPLICATION_JSON_VALUE)
	JsonNode readReminder(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int reminderId);

	@PostMapping(path = "/{municipalityId}/professional-web/reminders", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	JsonNode createReminder(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestBody final JsonNode body);

	@PutMapping(path = "/{municipalityId}/professional-web/reminders/{reminderId}", consumes = APPLICATION_JSON_VALUE)
	void updateReminder(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int reminderId, @RequestBody final JsonNode body);

	@DeleteMapping(path = "/{municipalityId}/professional-web/reminders/{reminderId}")
	void removeReminder(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int reminderId);

	@GetMapping(path = "/{municipalityId}/professional-web/services/{serviceId}/job-stimulus", produces = APPLICATION_JSON_VALUE)
	JsonNode readJobStimulus(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId);

	@GetMapping(path = "/{municipalityId}/professional-web/job-stimulus/end-date", produces = APPLICATION_JSON_VALUE)
	JsonNode readJobStimulusEndDate(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestParam final String fromDate);

	@PostMapping(path = "/{municipalityId}/professional-web/job-stimulus", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	JsonNode saveJobStimulus(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestBody final JsonNode body);

	@GetMapping(path = "/{municipalityId}/professional-web/services/{serviceId}/calculations/proposal", produces = APPLICATION_JSON_VALUE)
	JsonNode readCalculationProposal(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId);

	@GetMapping(path = "/{municipalityId}/professional-web/services/{serviceId}/calculations/latest", produces = APPLICATION_JSON_VALUE)
	JsonNode listLatestCalculations(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId);

	@GetMapping(path = "/{municipalityId}/professional-web/calculations/{calculationId}", produces = APPLICATION_JSON_VALUE)
	JsonNode readCalculation(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int calculationId);

	@GetMapping(path = "/{municipalityId}/professional-web/calculations/{calculationId}/edit", produces = APPLICATION_JSON_VALUE)
	JsonNode readCalculationForEdit(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int calculationId);

	@PostMapping(path = "/{municipalityId}/professional-web/calculations/place-persons", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	JsonNode placePersons(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestBody final JsonNode body);

	@PostMapping(path = "/{municipalityId}/professional-web/calculations/amount", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	JsonNode readAmount(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestBody final JsonNode body);

	@PostMapping(path = "/{municipalityId}/professional-web/calculations/shared-cost", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	JsonNode readSharedCost(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestBody final JsonNode body);

	@PostMapping(path = "/{municipalityId}/professional-web/calculations/job-stimuli", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	JsonNode readJobStimuliForCalculation(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestBody final JsonNode body);

	@PostMapping(path = "/{municipalityId}/professional-web/services/{serviceId}/calculations", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	JsonNode createServiceCalculation(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId, @RequestBody final JsonNode body);

	@PutMapping(path = "/{municipalityId}/professional-web/calculations/{calculationId}", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	JsonNode updateCalculation(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int calculationId, @RequestBody final JsonNode body);

	@DeleteMapping(path = "/{municipalityId}/professional-web/calculations/{calculationId}")
	void deleteCalculation(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int calculationId);

	@GetMapping(path = "/{municipalityId}/professional-web/persons/{partyId}/documents", produces = APPLICATION_JSON_VALUE)
	JsonNode listDocuments(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final String partyId);

	@GetMapping(path = "/{municipalityId}/professional-web/journal-notes/{id}", produces = APPLICATION_JSON_VALUE)
	JsonNode readJournalNote(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int id);

	@GetMapping(path = "/{municipalityId}/professional-web/journal-notes/{id}/edit", produces = APPLICATION_JSON_VALUE)
	JsonNode readJournalNoteForEdit(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int id);

	@GetMapping(path = "/{municipalityId}/professional-web/documents/{id}", produces = APPLICATION_JSON_VALUE)
	JsonNode readDocument(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int id);

	@GetMapping(path = "/{municipalityId}/professional-web/documents/{id}/edit", produces = APPLICATION_JSON_VALUE)
	JsonNode readDocumentForEdit(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int id);

	@GetMapping(path = "/{municipalityId}/professional-web/services/{serviceId}/journal-notes/proposal", produces = APPLICATION_JSON_VALUE)
	JsonNode readJournalNoteProposal(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId);

	@GetMapping(path = "/{municipalityId}/professional-web/services/{serviceId}/documents/proposal", produces = APPLICATION_JSON_VALUE)
	JsonNode readDocumentProposal(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId);

	@PostMapping(path = "/{municipalityId}/professional-web/journal-notes", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	JsonNode createJournalNote(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestBody final JsonNode body);

	@PostMapping(path = "/{municipalityId}/professional-web/documents", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	JsonNode createDocument(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@RequestBody final JsonNode body);

	@PutMapping(path = "/{municipalityId}/professional-web/journal-notes/{id}", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	JsonNode updateJournalNote(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int id, @RequestBody final JsonNode body);

	@PutMapping(path = "/{municipalityId}/professional-web/documents/{id}", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	JsonNode updateDocument(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int id, @RequestBody final JsonNode body);

	@GetMapping(path = "/{municipalityId}/professional-web/decisions/{decisionId}/pdf", produces = APPLICATION_PDF_VALUE)
	byte[] printDecision(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int decisionId);

	@GetMapping(path = "/{municipalityId}/professional-web/documents/{id}/pdf", produces = APPLICATION_PDF_VALUE)
	byte[] printDocument(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int id);

	@GetMapping(path = "/{municipalityId}/professional-web/calculations/{calculationId}/pdf", produces = APPLICATION_PDF_VALUE)
	byte[] printCalculation(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int calculationId);
}
