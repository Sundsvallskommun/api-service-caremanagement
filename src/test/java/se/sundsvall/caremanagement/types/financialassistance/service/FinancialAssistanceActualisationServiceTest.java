package se.sundsvall.caremanagement.types.financialassistance.service;

import java.io.IOException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import se.sundsvall.caremanagement.core.api.model.PatchErrand;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.decisions.api.model.Decision;
import se.sundsvall.caremanagement.decisions.service.DecisionService;
import se.sundsvall.caremanagement.lifecare.service.ActualisationService;
import se.sundsvall.caremanagement.lifecare.service.AttachmentUpload;
import se.sundsvall.caremanagement.lifecare.service.model.ActualisationSummary;
import se.sundsvall.caremanagement.types.financialassistance.api.model.ArchiveActualisationRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.RecordActualisationRequest;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.dept44.support.Identifier;

import static java.time.Month.JANUARY;
import static java.time.Month.JUNE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@ExtendWith(MockitoExtension.class)
class FinancialAssistanceActualisationServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "my-namespace";
	private static final String ERRAND_ID = "errand-1";
	private static final String APPLICANT_PARTY_ID = "f47ac10b-58cc-4372-a567-0e02b2c3d479";

	@Mock
	private ActualisationService actualisationServiceMock;

	@Mock
	private DecisionService decisionServiceMock;

	@Mock
	private ErrandService errandServiceMock;

	@Mock
	private FinancialAssistanceRepository financialAssistanceRepositoryMock;

	@InjectMocks
	private FinancialAssistanceActualisationService service;

	/** The errand's arrival stamp — "datum för inskickandet" — 17 June, deliberately not the 1st. */
	private static final OffsetDateTime SUBMITTED_AT = OffsetDateTime.of(2026, 6, 17, 9, 15, 0, 0, ZoneOffset.ofHours(2));

	private static FinancialAssistanceEntity submittedErrand() {
		return FinancialAssistanceEntity.create().withCreated(SUBMITTED_AT);
	}

	private static Decision recordedActualisation(final String value) {
		return Decision.create().withDecisionType("ACTUALISATION").withValue(value);
	}

	@Test
	void listActualisationsResolvesPartyDefaultsPeriodAndMaps() {
		final var summary = new ActualisationSummary(5012, "Ansökan", "Ekonomiskt bistånd", "2026-06-01", "Nyansökan", "Försörjningsstöd",
			"Den enskilde", "Anna Andersson", "IFO", "Pågående", 8801, 7700, 9900);
		when(actualisationServiceMock.listActualisations(eq(MUNICIPALITY_ID), isNull(), eq(APPLICANT_PARTY_ID), any(LocalDate.class), any(LocalDate.class))).thenReturn(List.of(summary));

		final var result = service.listActualisations(MUNICIPALITY_ID, APPLICANT_PARTY_ID, null, null);

		assertThat(result).singleElement().satisfies(actualisation -> {
			assertThat(actualisation.getId()).isEqualTo(5012);
			assertThat(actualisation.getType()).isEqualTo("Ansökan");
			assertThat(actualisation.getName()).isEqualTo("Ekonomiskt bistånd");
			assertThat(actualisation.getDate()).isEqualTo("2026-06-01");
			assertThat(actualisation.getReason()).isEqualTo("Nyansökan");
			assertThat(actualisation.getRegards()).isEqualTo("Försörjningsstöd");
			assertThat(actualisation.getFromWho()).isEqualTo("Den enskilde");
			assertThat(actualisation.getCaseworker()).isEqualTo("Anna Andersson");
			assertThat(actualisation.getOrganization()).isEqualTo("IFO");
			assertThat(actualisation.getStatus()).isEqualTo("Pågående");
			assertThat(actualisation.getInvestigationId()).isEqualTo(8801);
			assertThat(actualisation.getServiceId()).isEqualTo(7700);
			assertThat(actualisation.getDecisionId()).isEqualTo(9900);
		});

		final var fromCaptor = ArgumentCaptor.forClass(LocalDate.class);
		final var toCaptor = ArgumentCaptor.forClass(LocalDate.class);
		verify(actualisationServiceMock).listActualisations(eq(MUNICIPALITY_ID), isNull(), eq(APPLICANT_PARTY_ID), fromCaptor.capture(), toCaptor.capture());
		assertThat(toCaptor.getValue()).isEqualTo(LocalDate.now());
		assertThat(fromCaptor.getValue()).isEqualTo(toCaptor.getValue().minusMonths(24));
	}

	@Test
	void listActualisationsUsesExplicitPeriod() {
		when(actualisationServiceMock.listActualisations(MUNICIPALITY_ID, null, APPLICANT_PARTY_ID, LocalDate.of(2026, JANUARY, 1), LocalDate.of(2026, JUNE, 30))).thenReturn(List.of());

		final var result = service.listActualisations(MUNICIPALITY_ID, APPLICANT_PARTY_ID, LocalDate.of(2026, JANUARY, 1), LocalDate.of(2026, JUNE, 30));

		assertThat(result).isEmpty();
		verify(actualisationServiceMock).listActualisations(MUNICIPALITY_ID, null, APPLICANT_PARTY_ID, LocalDate.of(2026, JANUARY, 1), LocalDate.of(2026, JUNE, 30));
	}

	private void applicantOwnsActualisation5012(final String errandId) {
		when(actualisationServiceMock.listActualisations(eq(MUNICIPALITY_ID), eq(errandId), eq(APPLICANT_PARTY_ID), any(LocalDate.class), any(LocalDate.class)))
			.thenReturn(List.of(new ActualisationSummary(5012, "Ansökan", "EB", "2026-06-01", "Nyansökan", "Försörjningsstöd", "Den enskilde", "Anna", "IFO", "Pågående", 8801, 7700, 9900)));
	}

	@Test
	void archiveToActualisationForwardsFileWithDefaultsWhenNoMetadata() {
		applicantOwnsActualisation5012(null);
		final var file = new MockMultipartFile("file", "tillaggsansokan.pdf", "application/pdf", new byte[] {
			1, 2, 3
		});

		service.archiveToActualisation(MUNICIPALITY_ID, NAMESPACE, APPLICANT_PARTY_ID, 5012, file, null);

		verify(actualisationServiceMock).uploadAttachment(MUNICIPALITY_ID, null, APPLICANT_PARTY_ID, 5012, new AttachmentUpload("1", "1", "tillaggsansokan.pdf", "Draken", "tillaggsansokan.pdf", new byte[] {
			1, 2, 3
		}));
		// No errandId → nothing recorded on an errand.
		verify(decisionServiceMock, never()).create(any(), any(), any(), any());
	}

	@Test
	void archiveToActualisationUsesRequestMetadataWhenProvided() {
		final var file = new MockMultipartFile("file", "tillaggsansokan.pdf", "application/pdf", new byte[] {
			9
		});
		final var request = ArchiveActualisationRequest.create()
			.withTitle("Tilläggsansökan juni")
			.withDocumentType("KOMPLETTERING")
			.withDocumentSenderType("MYNDIGHET")
			.withSenderName("Sundsvalls kommun");
		applicantOwnsActualisation5012(null);

		service.archiveToActualisation(MUNICIPALITY_ID, NAMESPACE, APPLICANT_PARTY_ID, 5012, file, request);

		verify(actualisationServiceMock).uploadAttachment(MUNICIPALITY_ID, null, APPLICANT_PARTY_ID, 5012, new AttachmentUpload("KOMPLETTERING", "MYNDIGHET", "Tilläggsansökan juni", "Sundsvalls kommun", "tillaggsansokan.pdf", new byte[] {
			9
		}));
		verify(decisionServiceMock, never()).create(any(), any(), any(), any());
	}

	@Test
	void archiveToActualisationRecordsActualisationDecisionWhenErrandIdPresent() {
		final var file = new MockMultipartFile("file", "tillaggsansokan.pdf", "application/pdf", new byte[] {
			7
		});
		final var request = ArchiveActualisationRequest.create().withErrandId(ERRAND_ID);
		applicantOwnsActualisation5012(ERRAND_ID);

		service.archiveToActualisation(MUNICIPALITY_ID, NAMESPACE, APPLICANT_PARTY_ID, 5012, file, request);

		verify(actualisationServiceMock).uploadAttachment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(APPLICANT_PARTY_ID), eq(5012),
			argThat(attachment -> "tillaggsansokan.pdf".equals(attachment.fileName()) && "1".equals(attachment.documentType()) && "1".equals(attachment.documentSenderType())
				&& "tillaggsansokan.pdf".equals(attachment.title()) && "Draken".equals(attachment.senderName())));

		final var decisionCaptor = ArgumentCaptor.forClass(Decision.class);
		verify(decisionServiceMock).create(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(ERRAND_ID), decisionCaptor.capture());
		final var decision = decisionCaptor.getValue();
		assertThat(decision.getDecisionType()).isEqualTo("ACTUALISATION");
		assertThat(decision.getValue()).isEqualTo("5012");
		assertThat(decision.getCreatedBy()).isEqualTo("drakel");
		assertThat(decision.getDescription()).contains("id 5012");
	}

	@Test
	void archiveToActualisationWrapsUnreadableFileAs400() throws IOException {
		applicantOwnsActualisation5012(null);
		final var file = mock(MultipartFile.class);
		when(file.getOriginalFilename()).thenReturn("tillaggsansokan.pdf");
		when(file.getBytes()).thenThrow(new IOException("stream closed"));

		assertThatThrownBy(() -> service.archiveToActualisation(MUNICIPALITY_ID, NAMESPACE, APPLICANT_PARTY_ID, 5012, file, null))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasMessage("Bad Request: Could not read the uploaded file: stream closed");

		verify(actualisationServiceMock, never()).uploadAttachment(eq(MUNICIPALITY_ID), any(), any(), any(), any());
	}

	@Test
	void archiveToActualisationForeignActualisationYields404() {
		applicantOwnsActualisation5012(null);
		final var file = new MockMultipartFile("file", "x.pdf", "application/pdf", new byte[] {
			1
		});

		assertThatThrownBy(() -> service.archiveToActualisation(MUNICIPALITY_ID, NAMESPACE, APPLICANT_PARTY_ID, 9999, file, null))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", NOT_FOUND)
			.hasMessage("Not Found: No Lifecare actualisation '9999' found for the given applicant");

		verify(actualisationServiceMock, never()).uploadAttachment(eq(MUNICIPALITY_ID), any(), any(), any(), any());
	}

	private static RecordActualisationRequest writeBackRequest() {
		return RecordActualisationRequest.create().withActualisationId(4711).withServiceId(7700).withAssignedUserId("anna01ker");
	}

	private void sentByPwDrakel() {
		Identifier.set(Identifier.parse("pw-drakel; type=processEngine"));
	}

	@AfterEach
	void removeIdentifier() {
		Identifier.remove();
	}

	@Test
	void writeBackActualisationRecordsTheDecisionThenTheInsatsThenTheAssignment() {
		sentByPwDrakel();
		when(financialAssistanceRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(Optional.of(submittedErrand()));

		service.writeBackActualisation(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, writeBackRequest());

		final InOrder order = inOrder(decisionServiceMock, financialAssistanceRepositoryMock, errandServiceMock);
		order.verify(decisionServiceMock).create(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(ERRAND_ID), argThat(decision -> "ACTUALISATION".equals(decision.getDecisionType())
			&& "4711".equals(decision.getValue())
			&& "Actualisation created in Lifecare (id 4711).".equals(decision.getDescription())));
		order.verify(financialAssistanceRepositoryMock).updateLifecareServiceId(ERRAND_ID, 7700);
		order.verify(errandServiceMock).updateErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, PatchErrand.create().withAssignedUserId("anna01ker"));
		verify(decisionServiceMock).existsOnAnotherErrand("ACTUALISATION", "4711", ERRAND_ID);
	}

	@Test
	void writeBackActualisationWithoutInsatsOrCaseworkerRecordsOnlyTheDecision() {
		sentByPwDrakel();
		when(financialAssistanceRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(Optional.of(submittedErrand()));

		service.writeBackActualisation(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, RecordActualisationRequest.create().withActualisationId(4711).withAssignedUserId(" "));

		verify(decisionServiceMock).create(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(ERRAND_ID), any(Decision.class));
		verify(financialAssistanceRepositoryMock, never()).updateLifecareServiceId(any(), any());
		verify(errandServiceMock, never()).updateErrand(any(), any(), any(), any());
	}

	@Test
	void writeBackActualisationAlreadyRecordedWritesNothing() {
		sentByPwDrakel();
		when(decisionServiceMock.readAll(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(List.of(recordedActualisation("4711")));
		when(financialAssistanceRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(Optional.of(submittedErrand()));

		service.writeBackActualisation(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, writeBackRequest());

		verify(decisionServiceMock, never()).create(any(), any(), any(), any());
		verify(decisionServiceMock, never()).existsOnAnotherErrand(any(), any(), any());
		verify(financialAssistanceRepositoryMock, never()).updateLifecareServiceId(any(), any());
		verify(errandServiceMock, never()).updateErrand(any(), any(), any(), any());
	}

	@Test
	void writeBackActualisationWhenTheErrandHasAnotherActualisationIsAConflict() {
		sentByPwDrakel();
		when(decisionServiceMock.readAll(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(List.of(recordedActualisation("5012")));
		when(financialAssistanceRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(Optional.of(submittedErrand()));

		assertThatThrownBy(() -> service.writeBackActualisation(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, writeBackRequest()))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", CONFLICT)
			.hasMessage("Conflict: Errand 'errand-1' already has Lifecare actualisation 5012 recorded");

		verify(decisionServiceMock, never()).create(any(), any(), any(), any());
	}

	@Test
	void writeBackActualisationHeldByAnotherErrandIsAConflict() {
		sentByPwDrakel();
		when(financialAssistanceRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(Optional.of(submittedErrand()));
		when(decisionServiceMock.existsOnAnotherErrand("ACTUALISATION", "4711", ERRAND_ID)).thenReturn(true);

		assertThatThrownBy(() -> service.writeBackActualisation(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, writeBackRequest()))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", CONFLICT)
			.hasMessage("Conflict: Lifecare actualisation 4711 is recorded on another errand");

		verify(decisionServiceMock, never()).create(any(), any(), any(), any());
	}

	@Test
	void writeBackActualisationForAnErrandThatIsNotFinancialAssistanceIsNotFound() {
		sentByPwDrakel();
		when(financialAssistanceRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.writeBackActualisation(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, writeBackRequest()))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", NOT_FOUND)
			.hasMessage("Not Found: Errand 'errand-1' is not a financial assistance errand");

		verify(decisionServiceMock, never()).create(any(), any(), any(), any());
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"joe01doe; type=adAccount", "pw-drakel; type=adAccount", "pw-alkt; type=processEngine"
	})
	void writeBackActualisationFromAnotherSenderIsForbidden(final String sender) {
		Identifier.set(Identifier.parse(sender));

		assertThatThrownBy(() -> service.writeBackActualisation(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, writeBackRequest()))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", FORBIDDEN)
			.hasMessage("Forbidden: Only pw-drakel may record the actualisation of an errand");

		verifyNoInteractions(decisionServiceMock, errandServiceMock);
		verify(financialAssistanceRepositoryMock, never()).findByErrandId(any());
	}
}
