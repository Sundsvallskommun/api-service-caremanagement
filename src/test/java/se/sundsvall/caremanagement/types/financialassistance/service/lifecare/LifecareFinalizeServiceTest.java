package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.SavedDecision;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CommunicationChannels;
import se.sundsvall.caremanagement.types.financialassistance.api.model.FinalizeDecision;
import se.sundsvall.caremanagement.types.financialassistance.api.model.FinalizeRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.FinalizeResponse;
import se.sundsvall.caremanagement.types.financialassistance.service.FinancialAssistanceFinalizeService;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static java.time.Month.SEPTEMBER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;

/**
 * Ported from the Draken BFF's finalize-request.test.ts and errand-finalize.service.test.ts: the finalize request is
 * built from the beslut as it stands in Lifecare.
 */
@ExtendWith(MockitoExtension.class)
class LifecareFinalizeServiceTest {

	private static SavedDecision saved() {
		return new SavedDecision().id(98).decisionTypeCode(153).category(0).date("2026-09-23").periodFrom("2026-09-01").periodTo("2026-09-30")
			.reasonCode(19).reason("Arbetar deltid ofrivilligt, otillräcklig inkomst").amount(new BigDecimal("3000")).message("<p>Beslut</p>").locked(false);
	}

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String ERRAND_ID = "errand-1";
	private static final String DECIDED_BY = "jane02doe";
	private static final CommunicationChannels COMMUNICATION = CommunicationChannels.create().withMinaSidor(true).withDigitalMailbox(false).withLetter(true);

	@Mock
	private LifecareErrandService errandServiceMock;

	@Mock
	private LifecareIntegratorIntegration lifecareIntegratorIntegrationMock;

	@Mock
	private FinancialAssistanceFinalizeService finalizeServiceMock;

	@Captor
	private ArgumentCaptor<FinalizeRequest> requestCaptor;

	private LifecareFinalizeService service;

	@BeforeEach
	void setUp() {
		final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
		service = new LifecareFinalizeService(errandServiceMock, lifecareIntegratorIntegrationMock, finalizeServiceMock, validator);
	}

	private static FinalizeRequest withoutDecision() {
		return FinalizeRequest.create().withCommunication(COMMUNICATION).withHouseholdSizeChanged(true);
	}

	private LifecareErrand linkedTo(final Integer decisionId) {
		final var errand = new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 1, 31, decisionId, null, 2026, 9);
		when(errandServiceMock.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(errand);
		return errand;
	}

	@Test
	void finalizesARequestCarryingADecisionAsItIs() {
		final var request = withoutDecision().withDecision(FinalizeDecision.create().withOutcome("AVSLAG"));
		final var response = FinalizeResponse.create().withDecisionId("decision-1");
		when(finalizeServiceMock.finalizeErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, request, DECIDED_BY)).thenReturn(response);

		assertThat(service.finalizeErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, request, DECIDED_BY)).isSameAs(response);
		verifyNoInteractions(errandServiceMock, lifecareIntegratorIntegrationMock);
	}

	@Test
	void buildsTheDecisionFromTheLifecareBeslut() {
		linkedTo(98);
		when(lifecareIntegratorIntegrationMock.readDecision(MUNICIPALITY_ID, ERRAND_ID, 98)).thenReturn(saved());
		final var response = FinalizeResponse.create().withDecisionId("decision-1");
		when(finalizeServiceMock.finalizeErrand(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(ERRAND_ID), requestCaptor.capture(), eq(DECIDED_BY))).thenReturn(response);

		assertThat(service.finalizeErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, withoutDecision(), DECIDED_BY)).isSameAs(response);

		final var request = requestCaptor.getValue();
		assertThat(request.getDecision()).isEqualTo(FinalizeDecision.create()
			.withOutcome("BIFALL")
			.withReason("Arbetar deltid ofrivilligt, otillräcklig inkomst")
			.withPeriodFrom(LocalDate.of(2026, SEPTEMBER, 1))
			.withPeriodTo(LocalDate.of(2026, SEPTEMBER, 30))
			.withAmount(new BigDecimal("3000"))
			.withDecisionMessage("<p>Beslut</p>"));
		assertThat(request.getCommunication()).isEqualTo(COMMUNICATION);
		assertThat(request.getHouseholdSizeChanged()).isTrue();
	}

	@Test
	void sendsNoAmountForAnAvslagAndReadsAPeriodWithATime() {
		linkedTo(98);
		final var avslag = saved().category(10).amount(new BigDecimal("500")).periodFrom("2026-09-01T00:00:00").periodTo("");
		when(lifecareIntegratorIntegrationMock.readDecision(MUNICIPALITY_ID, ERRAND_ID, 98)).thenReturn(avslag);
		when(finalizeServiceMock.finalizeErrand(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(ERRAND_ID), requestCaptor.capture(), eq(DECIDED_BY)))
			.thenReturn(FinalizeResponse.create());

		service.finalizeErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, withoutDecision(), DECIDED_BY);

		final var decision = requestCaptor.getValue().getDecision();
		assertThat(decision.getOutcome()).isEqualTo("AVSLAG");
		assertThat(decision.getAmount()).isEqualByComparingTo(BigDecimal.ZERO);
		assertThat(decision.getPeriodFrom()).isEqualTo(LocalDate.of(2026, SEPTEMBER, 1));
		assertThat(decision.getPeriodTo()).isNull();
	}

	@Test
	void refusesWhenNoBeslutHasBeenSaved() {
		linkedTo(null);

		assertThatThrownBy(() -> service.finalizeErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, withoutDecision(), DECIDED_BY))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasMessageContaining("Spara beslutet");
		verifyNoInteractions(lifecareIntegratorIntegrationMock, finalizeServiceMock);
	}

	@Test
	void refusesALifecareBeslutstypCaremDoesNotFinalize() {
		linkedTo(98);
		final var recovery = saved().category(9);
		when(lifecareIntegratorIntegrationMock.readDecision(MUNICIPALITY_ID, ERRAND_ID, 98)).thenReturn(recovery);

		assertThatThrownBy(() -> service.finalizeErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, withoutDecision(), DECIDED_BY))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasMessageContaining("inte går att verkställa");
		verifyNoInteractions(finalizeServiceMock);
	}

	@Test
	void refusesABeslutThatBreaksTheDecisionsRules() {
		linkedTo(98);
		final var tooLong = saved().message("x".repeat(8193)).periodTo("2026-08-31");
		when(lifecareIntegratorIntegrationMock.readDecision(MUNICIPALITY_ID, ERRAND_ID, 98)).thenReturn(tooLong);

		assertThatThrownBy(() -> service.finalizeErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, withoutDecision(), DECIDED_BY))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT)
			.hasMessageContaining("decision.decisionMessage")
			.hasMessageContaining("decision.periodTo");
		verifyNoInteractions(finalizeServiceMock);
	}

	@Test
	void refusesAPeriodLifecareWroteInAnUnreadableForm() {
		linkedTo(98);
		final var odd = saved().periodFrom("01.09.2026");
		when(lifecareIntegratorIntegrationMock.readDecision(MUNICIPALITY_ID, ERRAND_ID, 98)).thenReturn(odd);

		assertThatThrownBy(() -> service.finalizeErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, withoutDecision(), DECIDED_BY))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY);
		verify(finalizeServiceMock, never()).finalizeErrand(any(), any(), any(), any(), any());
	}

	@Test
	void readsNothingForAnUnidentifiedCaller() {
		assertThatThrownBy(() -> service.finalizeErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, withoutDecision(), " "))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST);
		verifyNoInteractions(errandServiceMock, lifecareIntegratorIntegrationMock, finalizeServiceMock);
	}
}
