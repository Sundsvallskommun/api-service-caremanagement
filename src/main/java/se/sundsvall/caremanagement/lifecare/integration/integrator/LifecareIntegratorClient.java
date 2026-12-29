package se.sundsvall.caremanagement.lifecare.integration.integrator;

import generated.se.sundsvall.lifecareintegrator.ActualisationProposal;
import generated.se.sundsvall.lifecareintegrator.AddJobStimulusPeriodRequest;
import generated.se.sundsvall.lifecareintegrator.Calculation;
import generated.se.sundsvall.lifecareintegrator.CalculationProposal;
import generated.se.sundsvall.lifecareintegrator.ChangeRecordRequest;
import generated.se.sundsvall.lifecareintegrator.ChangeReminderRequest;
import generated.se.sundsvall.lifecareintegrator.CreateCalculationRequest;
import generated.se.sundsvall.lifecareintegrator.CreateDocumentRequest;
import generated.se.sundsvall.lifecareintegrator.CreateJournalNoteRequest;
import generated.se.sundsvall.lifecareintegrator.CreateNormCalculationRequest;
import generated.se.sundsvall.lifecareintegrator.CreateReminderRequest;
import generated.se.sundsvall.lifecareintegrator.CreateResponse;
import generated.se.sundsvall.lifecareintegrator.DecisionReasonsResponse;
import generated.se.sundsvall.lifecareintegrator.DecisionRequest;
import generated.se.sundsvall.lifecareintegrator.DecisionTypesResponse;
import generated.se.sundsvall.lifecareintegrator.DecisionsResponse;
import generated.se.sundsvall.lifecareintegrator.DocumentTypesResponse;
import generated.se.sundsvall.lifecareintegrator.JobStimulusPeriodsResponse;
import generated.se.sundsvall.lifecareintegrator.JournalNoteTypesResponse;
import generated.se.sundsvall.lifecareintegrator.LatestNormCalculationsResponse;
import generated.se.sundsvall.lifecareintegrator.NormCalculation;
import generated.se.sundsvall.lifecareintegrator.NormCalculationCatalogue;
import generated.se.sundsvall.lifecareintegrator.NormCalculationChange;
import generated.se.sundsvall.lifecareintegrator.PagedActualisationResponse;
import generated.se.sundsvall.lifecareintegrator.PagedCalculationResponse;
import generated.se.sundsvall.lifecareintegrator.PagedDocumentResponse;
import generated.se.sundsvall.lifecareintegrator.PagedPaymentResponse;
import generated.se.sundsvall.lifecareintegrator.PaymentOptions;
import generated.se.sundsvall.lifecareintegrator.Person;
import generated.se.sundsvall.lifecareintegrator.RecordContent;
import generated.se.sundsvall.lifecareintegrator.RecordContentsResponse;
import generated.se.sundsvall.lifecareintegrator.RecordsResponse;
import generated.se.sundsvall.lifecareintegrator.RegisterPaymentRequest;
import generated.se.sundsvall.lifecareintegrator.RegisteredPaymentsResponse;
import generated.se.sundsvall.lifecareintegrator.ReminderOptions;
import generated.se.sundsvall.lifecareintegrator.RemindersResponse;
import generated.se.sundsvall.lifecareintegrator.SavedDecision;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.time.LocalDate;
import java.util.List;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
import se.sundsvall.dept44.support.Identifier;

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
		@PathVariable final String documentId, @RequestParam final String partyId);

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
		@RequestPart("partyId") final String partyId,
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

	@GetMapping(path = "/{municipalityId}/family-care/persons/{partyId}/records", produces = APPLICATION_JSON_VALUE)
	RecordsResponse getRecords(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final String partyId, @RequestParam final List<String> areas);

	@GetMapping(path = "/{municipalityId}/family-care/persons/{partyId}/journal-notes/contents", produces = APPLICATION_JSON_VALUE)
	RecordContentsResponse getJournalNoteContents(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME,
		required = false) final String sentBy,
		@PathVariable final String partyId, @RequestParam final List<String> areas);

	@GetMapping(path = "/{municipalityId}/family-care/persons/{partyId}/documents/contents", produces = APPLICATION_JSON_VALUE)
	RecordContentsResponse getDocumentContents(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final String partyId, @RequestParam final List<String> areas);

	@GetMapping(path = "/{municipalityId}/family-care/persons/{partyId}/journal-notes/{id}", produces = APPLICATION_JSON_VALUE)
	RecordContent getJournalNote(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final String partyId, @PathVariable final int id, @RequestParam final List<String> areas);

	@GetMapping(path = "/{municipalityId}/family-care/persons/{partyId}/documents/{id}", produces = APPLICATION_JSON_VALUE)
	RecordContent getDocument(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final String partyId, @PathVariable final int id, @RequestParam final List<String> areas);

	@PutMapping(path = "/{municipalityId}/family-care/persons/{partyId}/journal-notes/{id}", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	RecordContent changeJournalNote(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final String partyId, @PathVariable final int id, @RequestParam final List<String> areas, @RequestBody final ChangeRecordRequest body);

	@PutMapping(path = "/{municipalityId}/family-care/persons/{partyId}/documents/{id}", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	RecordContent changeDocument(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final String partyId, @PathVariable final int id, @RequestParam final List<String> areas, @RequestBody final ChangeRecordRequest body);

	@GetMapping(path = "/{municipalityId}/family-care/services/{serviceId}/journal-note-types", produces = APPLICATION_JSON_VALUE)
	JournalNoteTypesResponse getJournalNoteTypes(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME,
		required = false) final String sentBy,
		@PathVariable final int serviceId);

	@GetMapping(path = "/{municipalityId}/family-care/services/{serviceId}/document-types", produces = APPLICATION_JSON_VALUE)
	DocumentTypesResponse getDocumentTypes(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId);

	@PostMapping(path = "/{municipalityId}/family-care/services/{serviceId}/journal-notes", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	CreateResponse createJournalNote(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId, @RequestBody final CreateJournalNoteRequest body);

	@PostMapping(path = "/{municipalityId}/family-care/services/{serviceId}/documents", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	CreateResponse createDocument(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId, @RequestBody final CreateDocumentRequest body);

	@GetMapping(path = "/{municipalityId}/family-care/services/{serviceId}/norm-calculations", produces = APPLICATION_JSON_VALUE)
	LatestNormCalculationsResponse getLatestNormCalculations(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME,
		required = false) final String sentBy,
		@PathVariable final int serviceId);

	@GetMapping(path = "/{municipalityId}/family-care/services/{serviceId}/reminders", produces = APPLICATION_JSON_VALUE)
	RemindersResponse getReminders(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId);

	@GetMapping(path = "/{municipalityId}/family-care/services/{serviceId}/reminders/options", produces = APPLICATION_JSON_VALUE)
	ReminderOptions getReminderOptions(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId);

	@PostMapping(path = "/{municipalityId}/family-care/services/{serviceId}/reminders", consumes = APPLICATION_JSON_VALUE)
	void createReminder(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId, @RequestBody final CreateReminderRequest body);

	@PutMapping(path = "/{municipalityId}/family-care/services/{serviceId}/reminders/{reminderId}", consumes = APPLICATION_JSON_VALUE)
	void changeReminder(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId, @PathVariable final int reminderId, @RequestBody final ChangeReminderRequest body);

	@DeleteMapping(path = "/{municipalityId}/family-care/services/{serviceId}/reminders/{reminderId}")
	void removeReminder(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId, @PathVariable final int reminderId);

	@GetMapping(path = "/{municipalityId}/family-care/services/{serviceId}/job-stimulus-periods", produces = APPLICATION_JSON_VALUE)
	JobStimulusPeriodsResponse getJobStimulusPeriods(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME,
		required = false) final String sentBy,
		@PathVariable final int serviceId);

	@PostMapping(path = "/{municipalityId}/family-care/services/{serviceId}/job-stimulus-periods", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	JobStimulusPeriodsResponse addJobStimulusPeriod(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME,
		required = false) final String sentBy,
		@PathVariable final int serviceId, @RequestBody final AddJobStimulusPeriodRequest body);

	@GetMapping(path = "/{municipalityId}/family-care/services/{serviceId}/norm-calculations/catalogue", produces = APPLICATION_JSON_VALUE)
	NormCalculationCatalogue getNormCalculationCatalogue(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME,
		required = false) final String sentBy,
		@PathVariable final int serviceId);

	@PostMapping(path = "/{municipalityId}/family-care/services/{serviceId}/norm-calculations", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	NormCalculation createNormCalculation(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int serviceId, @RequestBody final CreateNormCalculationRequest body);

	@GetMapping(path = "/{municipalityId}/family-care/norm-calculations/{calculationId}", produces = APPLICATION_JSON_VALUE)
	NormCalculation getNormCalculation(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int calculationId);

	@PatchMapping(path = "/{municipalityId}/family-care/norm-calculations/{calculationId}", consumes = APPLICATION_JSON_VALUE, produces = APPLICATION_JSON_VALUE)
	NormCalculation changeNormCalculation(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int calculationId, @RequestBody final NormCalculationChange body);

	@GetMapping(path = "/{municipalityId}/family-care/persons/{partyId}/calculations/previous", produces = APPLICATION_JSON_VALUE)
	Calculation getPreviousCalculation(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final String partyId, @RequestParam final String before);

	// ---- Pass-through ----------------------------------------------------------------------------------------------
	//
	// Lifecare's internal api2 surface, which the integrator passes through under /professional-web/: the removal of a
	// beräkning and the prints.

	@DeleteMapping(path = "/{municipalityId}/professional-web/calculations/{calculationId}")
	void deleteCalculation(@PathVariable final String municipalityId, @RequestHeader(name = REFERENCE_HEADER, required = false) final String errandId, @RequestHeader(name = Identifier.HEADER_NAME, required = false) final String sentBy,
		@PathVariable final int calculationId);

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
