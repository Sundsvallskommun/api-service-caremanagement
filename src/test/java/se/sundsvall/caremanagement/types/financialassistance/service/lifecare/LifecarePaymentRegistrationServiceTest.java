package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.CreateResponse;
import generated.se.sundsvall.lifecareintegrator.RegisterPaymentRequest;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.transaction.PlatformTransactionManager;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentCreated;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentFixtures.payment;

@ExtendWith(MockitoExtension.class)
class LifecarePaymentRegistrationServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String ERRAND_ID = "e1";
	private static final LifecareErrand ERRAND = new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 1, null, null, null, 2026, 9);

	@Mock
	private LifecareErrandService errandService;
	@Mock
	private LifecareIntegratorIntegration lifecareIntegratorIntegrationMock;
	@Mock
	private PlatformTransactionManager transactionManager;

	@InjectMocks
	private LifecarePaymentRegistrationService service;

	@Captor
	private ArgumentCaptor<RegisterPaymentRequest> bodyCaptor;

	private static void assertProblem(final Throwable thrown, final HttpStatus status, final String detail) {
		assertThat(thrown).isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
			assertThat(problem.getStatus()).isEqualTo(status);
			assertThat(problem.getDetail()).contains(detail);
		});
	}

	@BeforeEach
	void setUp() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
	}

	@Test
	void registersTheUtbetalningInLifecareLinksItAndAnswersWithItsId() {
		when(lifecareIntegratorIntegrationMock.registerPayment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any())).thenReturn(new CreateResponse().id(4));

		final var created = service.register(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, payment());

		assertThat(created).isEqualTo(new LifecarePaymentCreated("4", true));
		verify(lifecareIntegratorIntegrationMock).registerPayment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), bodyCaptor.capture());
		assertThat(bodyCaptor.getValue().getAmount()).isEqualByComparingTo(BigDecimal.ONE);
		assertThat(bodyCaptor.getValue().getApplicationMonth()).isEqualTo("2026-09");
		assertThat(bodyCaptor.getValue().getPayeeId()).isEqualTo(2);
		// The errand is locked and held over the create, and released before the link.
		final var order = inOrder(transactionManager, errandService, lifecareIntegratorIntegrationMock);
		order.verify(transactionManager).getTransaction(any());
		order.verify(errandService).lock(ERRAND);
		order.verify(lifecareIntegratorIntegrationMock).registerPayment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any());
		order.verify(transactionManager).commit(any());
		order.verify(errandService).linkPayment(ERRAND, "4");
	}

	@ParameterizedTest
	@ValueSource(ints = {
		400, 403, 404, 409, 422
	})
	void passesTheIntegratorsAnswerToTheCreateOnWithItsStatusAndDetail(final int status) {
		final var answer = Problem.valueOf(HttpStatus.valueOf(status), "Lifecare godtog inte uppgifterna.");
		when(lifecareIntegratorIntegrationMock.registerPayment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any())).thenThrow(answer);

		assertThatThrownBy(() -> service.register(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, payment())).isSameAs(answer);
		verify(errandService).lock(ERRAND);
		verify(transactionManager).rollback(any());
		verify(errandService, never()).linkPayment(any(), anyString());
	}

	@Test
	void saysToCheckLifecareWhenItDidNotAnswerAndNeverRetries() {
		when(lifecareIntegratorIntegrationMock.registerPayment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any())).thenThrow(Problem.valueOf(BAD_GATEWAY, "Lifecare could not be reached (HttpTimeoutException)"));

		assertProblem(catchThrowable(() -> service.register(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, payment())), BAD_GATEWAY, "Kontrollera");
		verify(lifecareIntegratorIntegrationMock, times(1)).registerPayment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any());
	}

	@Test
	void saysToCheckLifecareOnAnyOtherFailureOfTheCreate() {
		when(lifecareIntegratorIntegrationMock.registerPayment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any())).thenThrow(new IllegalStateException("boom"));

		assertProblem(catchThrowable(() -> service.register(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, payment())), BAD_GATEWAY, "Kontrollera");
	}

	@Test
	void saysToCheckLifecareWhenItsAnswerCarriesNoId() {
		when(lifecareIntegratorIntegrationMock.registerPayment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any())).thenReturn(new CreateResponse());

		assertProblem(catchThrowable(() -> service.register(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, payment())), BAD_GATEWAY, "Kontrollera");
		verify(errandService, never()).linkPayment(any(), anyString());
	}

	@Test
	void saysToCheckLifecareWhenItAnsweredWithoutABody() {
		when(lifecareIntegratorIntegrationMock.registerPayment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any())).thenReturn(null);

		assertProblem(catchThrowable(() -> service.register(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, payment())), BAD_GATEWAY, "Kontrollera");
	}

	@Test
	void keepsTheRegistrationAndSaysSoWhenTheErrandCannotBeLinked() {
		when(lifecareIntegratorIntegrationMock.registerPayment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any())).thenReturn(new CreateResponse().id(4));
		doThrow(new IllegalStateException("db down")).when(errandService).linkPayment(ERRAND, "4");

		assertThat(service.register(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, payment())).isEqualTo(new LifecarePaymentCreated("4", false));
		verify(errandService, times(1)).linkPayment(ERRAND, "4");
	}

	@Test
	void saysNothingWasSentWhenTheIntegratorRefusedAtOnce() {
		when(lifecareIntegratorIntegrationMock.registerPayment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any())).thenThrow(Problem.valueOf(SERVICE_UNAVAILABLE, "Nothing is sent"));

		assertProblem(catchThrowable(() -> service.register(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, payment())), BAD_GATEWAY, "skickades inte");
		verify(errandService, never()).linkPayment(any(), anyString());
	}

	@Test
	void saysNothingWasSentWhenTheCircuitIsOpen() {
		when(lifecareIntegratorIntegrationMock.registerPayment(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any()))
			.thenThrow(CallNotPermittedException.createCallNotPermittedException(CircuitBreaker.ofDefaults("x")));

		assertProblem(catchThrowable(() -> service.register(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, payment())), BAD_GATEWAY, "skickades inte");
	}
}
