package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.CreateResponse;
import generated.se.sundsvall.lifecareintegrator.DecisionReason;
import generated.se.sundsvall.lifecareintegrator.DecisionRequest;
import generated.se.sundsvall.lifecareintegrator.DecisionType;
import generated.se.sundsvall.lifecareintegrator.SavedDecision;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionReason;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionSaveRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionType;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;

@ExtendWith(MockitoExtension.class)
class LifecareDecisionServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String ERRAND_ID = "errand-1";

	private static final List<DecisionType> TYPES = List.of(
		new DecisionType().code(152).name("EK Ekonomiskt bistånd 12 kap 1, 7 §§ SoL, avslag").category(10),
		new DecisionType().code(153).name("Ek Ekonomiskt bistånd 12 kap 1, 7 §§ SoL, bifall").category(0),
		new DecisionType().code(161).name("EK Återkrav").category(9));

	private static final LifecareDecisionSaveRequest BIFALL = new LifecareDecisionSaveRequest(153, null, LocalDate.of(2026, Month.SEPTEMBER, 1), LocalDate.of(2026, Month.SEPTEMBER, 30),
		new BigDecimal("3000"), 19, "<p>Beslut</p>", null, null);

	@Mock
	private LifecareErrandService errandServiceMock;

	@Mock
	private LifecareIntegratorIntegration lifecareIntegratorIntegrationMock;

	@Captor
	private ArgumentCaptor<DecisionRequest> bodyCaptor;

	@InjectMocks
	private LifecareDecisionService service;

	private LifecareErrand loaded(final Integer calculationId, final Integer decisionId) {
		final var errand = new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 1, calculationId, decisionId, null, 2026, 9);
		when(errandServiceMock.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(errand);
		return errand;
	}

	private void offersTheTypes() {
		when(lifecareIntegratorIntegrationMock.readDecisionTypes(MUNICIPALITY_ID, ERRAND_ID, 1)).thenReturn(TYPES);
	}

	private static SavedDecision saved(final int id) {
		return new SavedDecision().id(id).decisionTypeCode(153).category(0).date("2026-09-23").periodFrom("2026-09-01").periodTo("2026-09-30")
			.amount(new BigDecimal("3000")).reasonCode(19).reason("Arbetar deltid").message("<p>Beslut</p>").locked(false);
	}

	@Test
	void hasNoBeslutToShowBeforeOneIsSaved() {
		loaded(null, null);

		assertThat(service.read(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEmpty();
		verifyNoInteractions(lifecareIntegratorIntegrationMock);
	}

	@Test
	void showsTheSavedBeslutAsLifecareHasIt() {
		loaded(null, 98);
		when(lifecareIntegratorIntegrationMock.readDecision(MUNICIPALITY_ID, ERRAND_ID, 98)).thenReturn(saved(98));

		final var view = service.read(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID).orElseThrow();

		assertThat(view.id()).isEqualTo(98);
		assertThat(view.outcome()).isEqualTo("BIFALL");
		assertThat(view.amount()).isEqualByComparingTo("3000");
	}

	@Test
	void registersTheBeslutTheFirstTimeAndLinksTheErrandToIt() {
		final var errand = loaded(null, null);
		offersTheTypes();
		when(lifecareIntegratorIntegrationMock.registerDecision(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), isNull(), bodyCaptor.capture())).thenReturn(new CreateResponse().id(98));
		when(lifecareIntegratorIntegrationMock.readDecision(MUNICIPALITY_ID, ERRAND_ID, 98)).thenReturn(saved(98));

		final var view = service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, BIFALL);

		assertThat(view.id()).isEqualTo(98);
		assertThat(bodyCaptor.getValue()).satisfies(body -> {
			assertThat(body.getDecisionTypeCode()).isEqualTo(153);
			assertThat(body.getPeriodFrom()).isEqualTo(LocalDate.of(2026, Month.SEPTEMBER, 1));
			assertThat(body.getAmount()).isEqualByComparingTo("3000");
			assertThat(body.getReasonCode()).isEqualTo(19);
			assertThat(body.getWriteProtect()).isFalse();
		});
		final var order = inOrder(lifecareIntegratorIntegrationMock, errandServiceMock);
		order.verify(lifecareIntegratorIntegrationMock).registerDecision(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), isNull(), any());
		order.verify(errandServiceMock).linkDecision(errand, 98);
		order.verify(lifecareIntegratorIntegrationMock).readDecision(MUNICIPALITY_ID, ERRAND_ID, 98);
	}

	@Test
	void changesTheSameBeslutEveryTimeAfterNeverMakingASecondOne() {
		loaded(25, 98);
		offersTheTypes();
		when(lifecareIntegratorIntegrationMock.readDecision(MUNICIPALITY_ID, ERRAND_ID, 98)).thenReturn(saved(98));
		final var change = new LifecareDecisionSaveRequest(153, null, null, null, null, null, "<p>Ny</p>", true, 4);

		service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, change);

		verify(lifecareIntegratorIntegrationMock).changeDecision(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(98), bodyCaptor.capture());
		assertThat(bodyCaptor.getValue()).satisfies(body -> {
			assertThat(body.getMessage()).isEqualTo("<p>Ny</p>");
			assertThat(body.getWriteProtect()).isTrue();
			assertThat(body.getCoApplicantReasonCode()).isEqualTo(4);
			assertThat(body.getAmount()).isNull();
		});
		verify(lifecareIntegratorIntegrationMock, never()).registerDecision(any(), any(), anyInt(), any(), any());
		verify(errandServiceMock, never()).linkDecision(any(), anyInt());
	}

	@Test
	void refusesABeslutstypCaremCannotRegister() {
		loaded(null, null);
		offersTheTypes();
		final var aterkrav = new LifecareDecisionSaveRequest(161, null, null, null, null, null, null, null, null);

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, aterkrav))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT)
			.hasMessageContaining("EK Återkrav");
		verify(lifecareIntegratorIntegrationMock, never()).registerDecision(any(), any(), anyInt(), any(), any());
	}

	@Test
	void leavesABeslutstypTheInsatsDoesNotOfferToTheIntegrator() {
		loaded(null, null);
		offersTheTypes();
		final var unknown = new LifecareDecisionSaveRequest(999, null, null, null, null, null, null, null, null);
		final var refusal = Problem.valueOf(UNPROCESSABLE_CONTENT, "The service has no active decision type with code 999");
		when(lifecareIntegratorIntegrationMock.registerDecision(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), isNull(), any())).thenThrow(refusal);

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, unknown)).isSameAs(refusal);
	}

	@Test
	void refusesAnErrandWithoutInsats() {
		when(errandServiceMock.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID))
			.thenReturn(new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, null, null, null, null, null, null));

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, BIFALL))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", CONFLICT);
		verifyNoInteractions(lifecareIntegratorIntegrationMock);
	}

	@Test
	void warnsAgainstSavingAgainWhenTheBeslutWasMadeButTheErrandCouldNotBeLinked() {
		final var errand = loaded(null, null);
		offersTheTypes();
		when(lifecareIntegratorIntegrationMock.registerDecision(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), isNull(), any())).thenReturn(new CreateResponse().id(98));
		doThrow(Problem.valueOf(SERVICE_UNAVAILABLE, "db down")).when(errandServiceMock).linkDecision(errand, 98);

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, BIFALL))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY)
			.hasMessageContaining("Spara inte igen")
			.hasMessageContaining("98");
	}

	@Test
	void saysTheBeslutIsSurplusWhenAnotherSaveLinkedFirst() {
		final var errand = loaded(null, null);
		offersTheTypes();
		when(lifecareIntegratorIntegrationMock.registerDecision(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), isNull(), any())).thenReturn(new CreateResponse().id(98));
		doThrow(Problem.valueOf(CONFLICT, "linked")).when(errandServiceMock).linkDecision(errand, 98);

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, BIFALL))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", CONFLICT)
			.hasMessageContaining("överflödigt");
	}

	@ParameterizedTest
	@ValueSource(ints = {
		400, 403, 404, 409, 422
	})
	void passesOnLifecaresAnswerToACreateWithItsStatusAndDetail(final int status) {
		loaded(null, null);
		offersTheTypes();
		final var answer = Problem.valueOf(HttpStatus.valueOf(status), "Beslutsdatum saknas");
		when(lifecareIntegratorIntegrationMock.registerDecision(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), isNull(), any())).thenThrow(answer);

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, BIFALL)).isSameAs(answer);
		verify(errandServiceMock, never()).linkDecision(any(), anyInt());
	}

	@Test
	void tellsTheCaseworkerToCheckLifecareWhenACreateWentUnanswered() {
		loaded(null, null);
		offersTheTypes();
		when(lifecareIntegratorIntegrationMock.registerDecision(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), isNull(), any()))
			.thenThrow(Problem.valueOf(BAD_GATEWAY, "Lifecare timed out"))
			.thenThrow(new IllegalStateException("socket closed"))
			.thenReturn(new CreateResponse())
			.thenReturn(null);

		for (var attempt = 0; attempt < 4; attempt++) {
			assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, BIFALL))
				.isInstanceOf(ThrowableProblem.class)
				.hasFieldOrPropertyWithValue("status", BAD_GATEWAY)
				.hasMessageContaining("Kontrollera i Lifecare");
		}
		verify(errandServiceMock, never()).linkDecision(any(), anyInt());
	}

	@Test
	void listsTheBeslutstyperTheInsatsOffers() {
		loaded(null, null);
		offersTheTypes();

		final var types = service.types(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(types).extracting(LifecareDecisionType::code, LifecareDecisionType::outcome)
			.containsExactly(tuple(152, "AVSLAG"), tuple(153, "BIFALL"), tuple(161, null));
	}

	@Test
	void listsTheOrsakerOfABeslutstyp() {
		when(lifecareIntegratorIntegrationMock.readDecisionReasons(MUNICIPALITY_ID, 153))
			.thenReturn(List.of(new DecisionReason().code(19).name("Arbetar deltid ofrivilligt, otillräcklig inkomst").header("Arbetar deltid, ofrivilligt")));

		assertThat(service.reasons(MUNICIPALITY_ID, 153)).isEqualTo(List.of(
			new LifecareDecisionReason(19, "Arbetar deltid ofrivilligt, otillräcklig inkomst", "Arbetar deltid, ofrivilligt")));
		verifyNoInteractions(errandServiceMock);
	}

	@Test
	void hasNoPdfToGiveBeforeABeslutIsSaved() {
		loaded(null, null);

		assertThatThrownBy(() -> service.pdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", NOT_FOUND);
		verifyNoInteractions(lifecareIntegratorIntegrationMock);
	}

	@Test
	void printsTheSavedBeslut() {
		loaded(null, 98);
		final var pdf = "%PDF-1.7".getBytes();
		when(lifecareIntegratorIntegrationMock.printDecision(MUNICIPALITY_ID, ERRAND_ID, 98)).thenReturn(pdf);

		assertThat(service.pdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isSameAs(pdf);
	}

	@Test
	void saveWithoutACaseworkerIsRefusedBeforeLifecareIsCalled() {
		when(errandServiceMock.caller()).thenThrow(Problem.valueOf(BAD_REQUEST, "Missing or malformed required header 'X-Sent-By'"));

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, BIFALL))
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST);

		verifyNoInteractions(lifecareIntegratorIntegrationMock);
	}
}
