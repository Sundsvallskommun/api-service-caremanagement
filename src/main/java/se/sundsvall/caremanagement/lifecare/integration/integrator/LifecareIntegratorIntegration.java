package se.sundsvall.caremanagement.lifecare.integration.integrator;

import generated.se.sundsvall.lifecarefamilycare.ApiPaginationCompositePersonBasedAktualiseringDTO;
import generated.se.sundsvall.lifecarefamilycare.ApiPaginationCompositePersonBasedCalculationDTO;
import generated.se.sundsvall.lifecarefamilycare.ApiPaginationCompositePersonBasedDecisionDTO;
import generated.se.sundsvall.lifecarefamilycare.ApiPaginationCompositePersonBasedDocumentDTO;
import generated.se.sundsvall.lifecarefamilycare.ApiPaginationCompositePersonBasedPaymentDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedAktualiseringProposalDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedCalculationProposalDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedPersonDTO;
import generated.se.sundsvall.lifecarefamilycare.PostCalculationBodyRequest;
import generated.se.sundsvall.lifecareintegrator.AddJobStimulusPeriodRequest;
import generated.se.sundsvall.lifecareintegrator.Calculation;
import generated.se.sundsvall.lifecareintegrator.ChangeReminderRequest;
import generated.se.sundsvall.lifecareintegrator.CreateNormCalculationRequest;
import generated.se.sundsvall.lifecareintegrator.CreateReminderRequest;
import generated.se.sundsvall.lifecareintegrator.CreateResponse;
import generated.se.sundsvall.lifecareintegrator.DecisionReason;
import generated.se.sundsvall.lifecareintegrator.DecisionReasonsResponse;
import generated.se.sundsvall.lifecareintegrator.DecisionRequest;
import generated.se.sundsvall.lifecareintegrator.DecisionType;
import generated.se.sundsvall.lifecareintegrator.DecisionTypesResponse;
import generated.se.sundsvall.lifecareintegrator.JobStimulusPeriod;
import generated.se.sundsvall.lifecareintegrator.JobStimulusPeriodsResponse;
import generated.se.sundsvall.lifecareintegrator.NormCalculation;
import generated.se.sundsvall.lifecareintegrator.NormCalculationCatalogue;
import generated.se.sundsvall.lifecareintegrator.NormCalculationChange;
import generated.se.sundsvall.lifecareintegrator.PaymentOptions;
import generated.se.sundsvall.lifecareintegrator.Person;
import generated.se.sundsvall.lifecareintegrator.RegisterPaymentRequest;
import generated.se.sundsvall.lifecareintegrator.RegisteredPayment;
import generated.se.sundsvall.lifecareintegrator.RegisteredPaymentsResponse;
import generated.se.sundsvall.lifecareintegrator.Reminder;
import generated.se.sundsvall.lifecareintegrator.ReminderOptions;
import generated.se.sundsvall.lifecareintegrator.RemindersResponse;
import generated.se.sundsvall.lifecareintegrator.SavedDecision;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.lifecare.integration.ByteArrayMultipartFile;
import se.sundsvall.caremanagement.lifecare.integration.LifecareFamilyCare;
import se.sundsvall.caremanagement.lifecare.service.AttachmentUpload;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.MissingNode;

import static java.util.Optional.ofNullable;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.MediaType.APPLICATION_PDF_VALUE;
import static se.sundsvall.caremanagement.lifecare.integration.integrator.IntegratorSender.resolveSenderWhenNoCaller;

/**
 * Everything careM reads and writes in Lifecare, through {@code api-service-lifecare-integrator}. The FamilyCare
 * surface
 * takes party ids and maps the answers back into FamilyCare's DTOs for the {@code lifecare} services; the payments are
 * the integrator's typed model; the rest passes Lifecare's own JSON objects through.
 */
@Component
@NamedInterface("integrator")
public class LifecareIntegratorIntegration implements LifecareFamilyCare {

	static final String ERROR_NOT_A_PDF = "Lifecare did not answer with a PDF";
	private static final String MUNICIPALITY_ID = "2281";
	private static final byte[] PDF_SIGNATURE = "%PDF".getBytes(StandardCharsets.US_ASCII);

	/**
	 * The start of the integrator's explanation when Lifecare holds no such person, {@code No person found for partyId ...}
	 * (its {@code FamilyCareService.PERSON_NOT_FOUND}). Deliberately not the bare 404: the same endpoint also answers 404
	 * {@code No person number found} when Party cannot resolve the partyId, and that must stay a failure.
	 */
	static final String PERSON_NOT_FOUND = "No person found for partyId";
	private static final String MISSING_FIELDS = "The assembled %s is missing required field(s): %s";

	private final LifecareIntegratorClient lifecareIntegratorClient;

	public LifecareIntegratorIntegration(final LifecareIntegratorClient lifecareIntegratorClient) {
		this.lifecareIntegratorClient = lifecareIntegratorClient;
	}

	@Override
	public ApiPaginationCompositePersonBasedCalculationDTO getCalculations(final String municipalityId, final String errandId, final String partyId, final LocalDate startDate, final LocalDate endDate) {
		return call("fetching calculations", () -> IntegratorCalculationMapper.toFamilyCare(
			lifecareIntegratorClient.getCalculations(municipalityId, errandId, resolveSenderWhenNoCaller(), partyId, startDate, endDate)));
	}

	@Override
	public ApiPaginationCompositePersonBasedDecisionDTO getDecisions(final String municipalityId, final String errandId, final String partyId, final LocalDate startDate, final LocalDate endDate) {
		return call("fetching decisions", () -> IntegratorCaseMapper.toDecisions(
			lifecareIntegratorClient.getDecisions(municipalityId, errandId, resolveSenderWhenNoCaller(), partyId, startDate, endDate)));
	}

	@Override
	public ApiPaginationCompositePersonBasedAktualiseringDTO getActualisations(final String municipalityId, final String errandId, final String partyId, final LocalDate startDate, final LocalDate endDate) {
		return call("fetching actualisations", () -> IntegratorCaseMapper.toActualisations(
			lifecareIntegratorClient.getActualisations(municipalityId, errandId, resolveSenderWhenNoCaller(), partyId, startDate, endDate), partyId));
	}

	@Override
	public ApiPaginationCompositePersonBasedPaymentDTO getPayments(final String municipalityId, final String errandId, final String partyId, final LocalDate startDate, final LocalDate endDate) {
		return call("fetching payments", () -> IntegratorCaseMapper.toPayments(
			lifecareIntegratorClient.getPayments(municipalityId, errandId, resolveSenderWhenNoCaller(), partyId, startDate, endDate)));
	}

	@Override
	public ApiPaginationCompositePersonBasedDocumentDTO getDocuments(final String municipalityId, final String errandId, final String partyId, final LocalDate startDate, final LocalDate endDate) {
		return call("fetching documents", () -> IntegratorCaseMapper.toDocuments(
			lifecareIntegratorClient.getDocuments(municipalityId, errandId, resolveSenderWhenNoCaller(), partyId, startDate, endDate)));
	}

	@Override
	public byte[] getDocumentContent(final String municipalityId, final String errandId, final String id) {
		return call("fetching document content", () -> lifecareIntegratorClient.getDocumentContent(municipalityId, errandId, resolveSenderWhenNoCaller(), id));
	}

	/**
	 * The person's master data, or {@code null} when Lifecare holds no such person. The integrator answers 404 with
	 * {@code No person found} for a person FamilyCare does not know — every first-time applicant — which is an answer and
	 * not a failure. Its other 404 (Party cannot resolve the partyId, {@code No person number found}) is not that answer:
	 * the identity is unknown, so it stays a failure.
	 */
	@Override
	public PersonBasedPersonDTO getPerson(final String municipalityId, final String errandId, final String partyId) {
		return call("fetching the person", () -> IntegratorCaseMapper.toPerson(personOrNull(municipalityId, errandId, partyId), partyId));
	}

	private Person personOrNull(final String municipalityId, final String errandId, final String partyId) {
		try {
			return lifecareIntegratorClient.getPerson(municipalityId, errandId, resolveSenderWhenNoCaller(), partyId);
		} catch (final ThrowableProblem e) {
			if (isPersonNotFound(e)) {
				return null;
			}
			throw e;
		}
	}

	private static boolean isPersonNotFound(final ThrowableProblem problem) {
		return problem.getStatus() == NOT_FOUND && ofNullable(problem.getDetail()).filter(detail -> detail.contains(PERSON_NOT_FOUND)).isPresent();
	}

	@Override
	public PersonBasedCalculationProposalDTO getCalculationProposal(final String municipalityId, final String errandId, final String partyId) {
		return call("fetching the calculation proposal", () -> IntegratorProposalMapper.toCalculationProposal(
			lifecareIntegratorClient.getCalculationProposal(municipalityId, errandId, resolveSenderWhenNoCaller(), partyId)));
	}

	@Override
	public PersonBasedAktualiseringProposalDTO getActualisationProposal(final String municipalityId, final String errandId, final String partyId) {
		return call("fetching the actualisation proposal", () -> IntegratorProposalMapper.toActualisationProposal(
			lifecareIntegratorClient.getActualisationProposal(municipalityId, errandId, resolveSenderWhenNoCaller(), partyId)));
	}

	// ---- Writes ------------------------------------------------------------------------------------------------------

	/**
	 * Creates the calculation in Lifecare. The fields the integrator requires are checked here rather than left to the
	 * gateway, so a body careM assembled incompletely comes back naming what is missing instead of as an opaque 400
	 * from two hops away.
	 */
	@Override
	public Integer createCalculation(final String municipalityId, final String errandId, final PostCalculationBodyRequest body) {
		final var request = IntegratorWriteMapper.toCalculation(body, body.getPersonId());
		requirePresent("calculation",
			new RequiredField("normId", request.getNormId()),
			new RequiredField("calculationDate", request.getCalculationDate()),
			new RequiredField("calculationFromDate", request.getCalculationFromDate()),
			new RequiredField("calculationToDate", request.getCalculationToDate()));

		return call("creating a calculation", () -> createdId(lifecareIntegratorClient.createCalculation(municipalityId, errandId, resolveSenderWhenNoCaller(), request)));
	}

	/**
	 * FamilyCare's {@code documentSenderType} is the integrator's {@code senderType}; the rest of the parts line up by
	 * name. The content is wrapped as an in-memory PDF part.
	 */
	@Override
	public void postActualisationAttachment(final String municipalityId, final String errandId, final Integer actualisationId, final AttachmentUpload attachment) {
		final var file = new ByteArrayMultipartFile("file", attachment.fileName(), APPLICATION_PDF_VALUE, attachment.content());
		call("uploading an actualisation attachment", () -> {
			lifecareIntegratorClient.addActualisationAttachment(municipalityId, errandId, resolveSenderWhenNoCaller(), actualisationId, attachment.documentType(), attachment.documentSenderType(), attachment.title(),
				attachment.senderName(), file);
			return null;
		});
	}

	/** One field the integrator declares non-nullable, paired with whatever the assembled request actually holds. */
	private record RequiredField(String name, Object value) {}

	// ---- The ProfessionalWeb route and the typed payments ------------------------------------------------------------
	//
	// A problem from the integrator passes on unchanged, so a caseworker sees Lifecare's reason; any other failure is a
	// 502. The ProfessionalWeb route names Sundsvall's Lifecare, the only one, so its municipality is fixed.

	/** The beslutstyper active on the insats, in Lifecare's order. */
	public List<DecisionType> readDecisionTypes(final String municipalityId, final String errandId, final int serviceId) {
		return Optional.ofNullable(callPassingOn(() -> lifecareIntegratorClient.getDecisionTypes(municipalityId, errandId, resolveSenderWhenNoCaller(), serviceId)))
			.map(DecisionTypesResponse::getDecisionTypes)
			.orElse(List.of());
	}

	public List<DecisionReason> readDecisionReasons(final String municipalityId, final int decisionCode) {
		return Optional.ofNullable(callPassingOn(() -> lifecareIntegratorClient.getDecisionTypeReasons(municipalityId, null, resolveSenderWhenNoCaller(), decisionCode)))
			.map(DecisionReasonsResponse::getReasons)
			.orElse(List.of());
	}

	public SavedDecision readDecision(final String municipalityId, final String errandId, final int decisionId) {
		return Optional.ofNullable(callPassingOn(() -> lifecareIntegratorClient.getSavedDecision(municipalityId, errandId, resolveSenderWhenNoCaller(), decisionId)))
			.orElseGet(SavedDecision::new);
	}

	/**
	 * Registers a beslut on an insats, read with the normberäkning when there is one. Not idempotent: a failure reaches
	 * the caller as it came, since only the caller can tell the caseworker whether the beslut may have been saved.
	 */
	public CreateResponse registerDecision(final String municipalityId, final String errandId, final int serviceId, final Integer calculationId, final DecisionRequest body) {
		return lifecareIntegratorClient.registerDecision(municipalityId, errandId, resolveSenderWhenNoCaller(), serviceId, calculationId, body);
	}

	public void changeDecision(final String municipalityId, final String errandId, final int decisionId, final DecisionRequest body) {
		runPassingOn(() -> lifecareIntegratorClient.changeDecision(municipalityId, errandId, resolveSenderWhenNoCaller(), decisionId, body));
	}

	public PaymentOptions readPaymentOptions(final String municipalityId, final String errandId, final int serviceId) {
		return Optional.ofNullable(callPassingOn(() -> lifecareIntegratorClient.getPaymentOptions(municipalityId, errandId, resolveSenderWhenNoCaller(), serviceId)))
			.orElseGet(PaymentOptions::new);
	}

	public List<RegisteredPayment> readRegisteredPayments(final String municipalityId, final String errandId, final int serviceId) {
		return Optional.ofNullable(callPassingOn(() -> lifecareIntegratorClient.getRegisteredPayments(municipalityId, errandId, resolveSenderWhenNoCaller(), serviceId)))
			.map(RegisteredPaymentsResponse::getPayments)
			.orElse(List.of());
	}

	/**
	 * Registers an utbetalning on an insats. Not idempotent and it moves money: never retried. A failure reaches the
	 * caller as it came, since only the caller can tell the caseworker whether the payment may have been made.
	 */
	public CreateResponse registerPayment(final String municipalityId, final String errandId, final int serviceId, final RegisterPaymentRequest body) {
		return lifecareIntegratorClient.registerPayment(municipalityId, errandId, resolveSenderWhenNoCaller(), serviceId, body);
	}

	/** The bevakningar on the insats and on what is under it, soonest first. */
	public List<Reminder> readReminders(final String municipalityId, final String errandId, final int serviceId) {
		return Optional.ofNullable(callPassingOn(() -> lifecareIntegratorClient.getReminders(municipalityId, errandId, resolveSenderWhenNoCaller(), serviceId)))
			.map(RemindersResponse::getReminders)
			.orElse(List.of());
	}

	public ReminderOptions readReminderOptions(final String municipalityId, final String errandId, final int serviceId) {
		return Optional.ofNullable(callPassingOn(() -> lifecareIntegratorClient.getReminderOptions(municipalityId, errandId, resolveSenderWhenNoCaller(), serviceId)))
			.orElseGet(ReminderOptions::new);
	}

	/** Creates a bevakning. Not idempotent. */
	public void createReminder(final String municipalityId, final String errandId, final int serviceId, final CreateReminderRequest body) {
		runPassingOn(() -> lifecareIntegratorClient.createReminder(municipalityId, errandId, resolveSenderWhenNoCaller(), serviceId, body));
	}

	public void changeReminder(final String municipalityId, final String errandId, final int serviceId, final int reminderId, final ChangeReminderRequest body) {
		runPassingOn(() -> lifecareIntegratorClient.changeReminder(municipalityId, errandId, resolveSenderWhenNoCaller(), serviceId, reminderId, body));
	}

	public void removeReminder(final String municipalityId, final String errandId, final int serviceId, final int reminderId) {
		runPassingOn(() -> lifecareIntegratorClient.removeReminder(municipalityId, errandId, resolveSenderWhenNoCaller(), serviceId, reminderId));
	}

	/** The sökandes and then the medsökandes jobbstimulans periods on the insats. */
	public List<JobStimulusPeriod> readJobStimulusPeriods(final String municipalityId, final String errandId, final int serviceId) {
		return Optional.ofNullable(callPassingOn(() -> lifecareIntegratorClient.getJobStimulusPeriods(municipalityId, errandId, resolveSenderWhenNoCaller(), serviceId)))
			.map(JobStimulusPeriodsResponse::getPeriods)
			.orElse(List.of());
	}

	/** Adds a period for the sökande, answering every period after the save. */
	public List<JobStimulusPeriod> addJobStimulusPeriod(final String municipalityId, final String errandId, final int serviceId, final AddJobStimulusPeriodRequest body) {
		return Optional.ofNullable(callPassingOn(() -> lifecareIntegratorClient.addJobStimulusPeriod(municipalityId, errandId, resolveSenderWhenNoCaller(), serviceId, body)))
			.map(JobStimulusPeriodsResponse::getPeriods)
			.orElse(List.of());
	}

	/** The norms and types Lifecare offers for a new beräkning on the insats. */
	public NormCalculationCatalogue readNormCalculationCatalogue(final String municipalityId, final String errandId, final int serviceId) {
		return Optional.ofNullable(callPassingOn(() -> lifecareIntegratorClient.getNormCalculationCatalogue(municipalityId, errandId, resolveSenderWhenNoCaller(), serviceId)))
			.orElseGet(NormCalculationCatalogue::new);
	}

	/**
	 * Creates a beräkning on an insats. Not idempotent: a failure reaches the caller as it came, since only the caller can
	 * tell the caseworker whether the beräkning may have been saved.
	 */
	public NormCalculation createNormCalculation(final String municipalityId, final String errandId, final int serviceId, final CreateNormCalculationRequest body) {
		return lifecareIntegratorClient.createNormCalculation(municipalityId, errandId, resolveSenderWhenNoCaller(), serviceId, body);
	}

	public NormCalculation readNormCalculation(final String municipalityId, final String errandId, final int calculationId) {
		return Optional.ofNullable(callPassingOn(() -> lifecareIntegratorClient.getNormCalculation(municipalityId, errandId, resolveSenderWhenNoCaller(), calculationId)))
			.orElseGet(NormCalculation::new);
	}

	/** Makes the change, has Lifecare count the beräkning again and saves it; Lifecare answers with it recounted. */
	public NormCalculation changeNormCalculation(final String municipalityId, final String errandId, final int calculationId, final NormCalculationChange change) {
		return Optional.ofNullable(callPassingOn(() -> lifecareIntegratorClient.changeNormCalculation(municipalityId, errandId, resolveSenderWhenNoCaller(), calculationId, change)))
			.orElseGet(NormCalculation::new);
	}

	/** The person's beräkning with the latest period before the month (yyyy-MM), empty when there is none. */
	public Optional<Calculation> readPreviousCalculation(final String municipalityId, final String errandId, final String partyId, final String before) {
		return Optional.ofNullable(callPassingOn(() -> lifecareIntegratorClient.getPreviousCalculation(municipalityId, errandId, resolveSenderWhenNoCaller(), partyId, before)));
	}

	/** Every beräkning on an insats, without rows, as an array. */
	public JsonNode listLatestCalculations(final String errandId, final int serviceId) {
		return defaultToMissing(callPassingOn(() -> lifecareIntegratorClient.listLatestCalculations(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), serviceId)));
	}

	public void deleteCalculation(final String errandId, final int calculationId) {
		runPassingOn(() -> lifecareIntegratorClient.deleteCalculation(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), calculationId));
	}

	public JsonNode listDocuments(final String errandId, final String partyId) {
		return defaultToMissing(callPassingOn(() -> lifecareIntegratorClient.listDocuments(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), partyId)));
	}

	/** A journalanteckning with its content, in view mode. */
	public JsonNode readJournalNote(final String errandId, final int id) {
		return defaultToMissing(callPassingOn(() -> lifecareIntegratorClient.readJournalNote(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), id)));
	}

	/** A journalanteckning as Lifecare's editor reads it, the object an update takes back. */
	public JsonNode readJournalNoteForEdit(final String errandId, final int id) {
		return defaultToMissing(callPassingOn(() -> lifecareIntegratorClient.readJournalNoteForEdit(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), id)));
	}

	/** A document with its content, in view mode. */
	public JsonNode readDocument(final String errandId, final int id) {
		return defaultToMissing(callPassingOn(() -> lifecareIntegratorClient.readDocument(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), id)));
	}

	/** A document as Lifecare's editor reads it, the object an update takes back. */
	public JsonNode readDocumentForEdit(final String errandId, final int id) {
		return defaultToMissing(callPassingOn(() -> lifecareIntegratorClient.readDocumentForEdit(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), id)));
	}

	public JsonNode readJournalNoteProposal(final String errandId, final int serviceId) {
		return defaultToMissing(callPassingOn(() -> lifecareIntegratorClient.readJournalNoteProposal(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), serviceId)));
	}

	public JsonNode readDocumentProposal(final String errandId, final int serviceId) {
		return defaultToMissing(callPassingOn(() -> lifecareIntegratorClient.readDocumentProposal(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), serviceId)));
	}

	/** Writes a new journalanteckning. Not idempotent. */
	public JsonNode createJournalNote(final String errandId, final JsonNode body) {
		return defaultToMissing(callPassingOn(() -> lifecareIntegratorClient.createJournalNote(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), body)));
	}

	/** Writes a new document. Not idempotent. */
	public JsonNode createDocument(final String errandId, final JsonNode body) {
		return defaultToMissing(callPassingOn(() -> lifecareIntegratorClient.createDocument(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), body)));
	}

	public JsonNode updateJournalNote(final String errandId, final int id, final JsonNode body) {
		return defaultToMissing(callPassingOn(() -> lifecareIntegratorClient.updateJournalNote(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), id, body)));
	}

	public JsonNode updateDocument(final String errandId, final int id, final JsonNode body) {
		return defaultToMissing(callPassingOn(() -> lifecareIntegratorClient.updateDocument(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), id, body)));
	}

	public byte[] printDecision(final String errandId, final int decisionId) {
		return requirePdf(callPassingOn(() -> lifecareIntegratorClient.printDecision(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), decisionId)));
	}

	public byte[] printDocument(final String errandId, final int id) {
		return requirePdf(callPassingOn(() -> lifecareIntegratorClient.printDocument(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), id)));
	}

	public byte[] printCalculation(final String errandId, final int calculationId) {
		return requirePdf(callPassingOn(() -> lifecareIntegratorClient.printCalculation(MUNICIPALITY_ID, errandId, resolveSenderWhenNoCaller(), calculationId)));
	}

	private static <T> T callPassingOn(final Supplier<T> operation) {
		try {
			return operation.get();
		} catch (final ThrowableProblem problem) {
			throw problem;
		} catch (final RuntimeException e) {
			throw Problem.valueOf(BAD_GATEWAY, "The call to lifecare-integrator failed (" + e.getClass().getSimpleName() + ")");
		}
	}

	private static void runPassingOn(final Runnable operation) {
		callPassingOn(() -> {
			operation.run();
			return null;
		});
	}

	private static JsonNode defaultToMissing(final JsonNode answer) {
		return Optional.ofNullable(answer).orElse(MissingNode.getInstance());
	}

	private static byte[] requirePdf(final byte[] body) {
		return Optional.ofNullable(body)
			.filter(pdf -> pdf.length >= PDF_SIGNATURE.length && Arrays.equals(pdf, 0, PDF_SIGNATURE.length, PDF_SIGNATURE, 0, PDF_SIGNATURE.length))
			.orElseThrow(() -> Problem.valueOf(BAD_GATEWAY, ERROR_NOT_A_PDF));
	}

	/**
	 * Fails with a {@code BAD_REQUEST} naming every required field the assembled request is missing. Sending the body
	 * anyway buys a constraint violation from two hops away that says far less about what careM got wrong.
	 */
	private static void requirePresent(final String what, final RequiredField... fields) {
		final var missing = Arrays.stream(fields)
			.filter(field -> field.value() == null)
			.map(RequiredField::name)
			.toList();

		if (!missing.isEmpty()) {
			throw Problem.valueOf(BAD_REQUEST, MISSING_FIELDS.formatted(what, String.join(", ", missing)));
		}
	}

	private static Integer createdId(final CreateResponse created) {
		return ofNullable(created).map(CreateResponse::getId).orElse(null);
	}

	/**
	 * Runs an integrator call, translating any failure into a {@code BAD_GATEWAY} problem. The cause's message is dropped
	 * for anything that is not already a clean problem: a transport failure embeds the request line, which here carries
	 * a party id and the query window.
	 */
	private <T> T call(final String action, final Supplier<T> operation) {
		try {
			return operation.get();
		} catch (final Exception e) {
			// Not logged here: the thrown Problem already carries the (payload-free) upstream descriptor and is logged by
			// the framework.
			throw Problem.valueOf(BAD_GATEWAY, "Lifecare integrator failed while %s (%s)".formatted(action, describe(e)));
		}
	}

	private static String describe(final Throwable e) {
		if (e instanceof final ThrowableProblem problem) {
			return ofNullable(problem.getStatus()).map(status -> status.value() + " " + problem.getMessage()).orElseGet(problem::getMessage);
		}
		return e.getClass().getSimpleName();
	}
}
