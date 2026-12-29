package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.RegisteredPayment;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecarePaymentStatus;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.CONFLICT;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentFixtures.options;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentFixtures.registered;

@ExtendWith(MockitoExtension.class)
class ErrandLifecarePaymentServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String ERRAND_ID = "e1";
	private static final LifecareErrand ERRAND = new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 1, null, null, null, 2026, 9);
	private static final List<RegisteredPayment> REGISTERED = List.of(registered(4, "2026-09-21", "2026-09", false), registered(5, "2026-09-22", "2026-09", true));

	@Mock
	private LifecareErrandService errandService;
	@Mock
	private LifecareIntegratorIntegration lifecareIntegratorIntegrationMock;

	@InjectMocks
	private ErrandLifecarePaymentService service;

	private static LifecareErrand errand(final Integer serviceId, final Integer year, final Integer month) {
		return new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, serviceId, null, null, null, year, month);
	}

	@Test
	void paymentOptions() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readPaymentOptions(MUNICIPALITY_ID, ERRAND_ID, 1)).thenReturn(options());

		final var options = service.paymentOptions(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(options.proposal().payeeId()).isEqualTo(2);
		assertThat(options.proposal().concernedMonth()).isEqualTo("2026-09");
		assertThat(options.payees()).hasSize(2);
	}

	@Test
	void paymentStatus() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readRegisteredPayments(MUNICIPALITY_ID, ERRAND_ID, 1)).thenReturn(REGISTERED);

		final var status = service.paymentStatus(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(status).isEqualTo(new LifecarePaymentStatus("2026-09", true, "2026-09-21", BigDecimal.ONE, "Utbetald", false));
	}

	@Test
	void paymentStatusCountsTheLinkedUtbetalningFiledUnderAnotherMonth() {
		final var october = new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 1, null, null, List.of("4"), 2026, 10);
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(october);
		when(lifecareIntegratorIntegrationMock.readRegisteredPayments(MUNICIPALITY_ID, ERRAND_ID, 1)).thenReturn(REGISTERED);

		assertThat(service.paymentStatus(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID))
			.isEqualTo(new LifecarePaymentStatus("2026-10", true, "2026-09-21", BigDecimal.ONE, "Utbetald", false));
	}

	@Test
	void paymentStatusUnavailableWithoutApplicationMonth() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(errand(1, 2026, null), errand(1, null, 9), errand(1, 0, 9), errand(1, 2026, 0));

		for (var call = 0; call < 4; call++) {
			assertThat(service.paymentStatus(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEqualTo(new LifecarePaymentStatus(null, false, null, null, null, true));
		}
		verifyNoInteractions(lifecareIntegratorIntegrationMock);
	}

	@Test
	void paymentStatusUnavailableWhenLifecareCannotBeRead() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readRegisteredPayments(MUNICIPALITY_ID, ERRAND_ID, 1)).thenThrow(Problem.valueOf(BAD_GATEWAY, "Lifecare could not be reached"));

		assertThat(service.paymentStatus(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEqualTo(new LifecarePaymentStatus("2026-09", false, null, null, null, true));
	}

	@Test
	void paymentStatusUnavailableWithoutInsats() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(errand(null, 2026, 9));

		assertThat(service.paymentStatus(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID).unavailable()).isTrue();
		verifyNoInteractions(lifecareIntegratorIntegrationMock);
	}

	@Test
	void registeredPayments() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readRegisteredPayments(MUNICIPALITY_ID, ERRAND_ID, 1)).thenReturn(REGISTERED);

		assertThat(service.registeredPayments(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).hasSize(2);
	}

	@Test
	void registeredPaymentsWithoutInsats() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(errand(null, 2026, 9));

		assertThatThrownBy(() -> service.registeredPayments(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(CONFLICT));
		verifyNoInteractions(lifecareIntegratorIntegrationMock);
	}
}
