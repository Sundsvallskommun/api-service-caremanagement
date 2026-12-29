package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.RegisteredPayment;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareSectionStatus;
import se.sundsvall.dept44.problem.Problem;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentFixtures.registered;

/**
 * Ported from the Draken BFF's errand-lifecare-section-status.service.test.ts, with the payment reading of
 * errand-lifecare-payments.service.ts (paymentStatus) inlined.
 */
@ExtendWith(MockitoExtension.class)
class LifecareSectionStatusServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String ERRAND_ID = "errand-1";

	private static final String CALCULATIONS = """
		[{"calculationId": 31, "date": "2026-09-24", "startDate": "2026-09-01", "endDate": "2026-09-30", "isFinalized": true},
		 {"calculationId": 29, "date": "2026-09-23", "startDate": "2026-12-01", "endDate": "2026-12-31", "isFinalized": false}]""";

	private static final List<RegisteredPayment> PAYMENTS = List.of(registered(1, "2026-09-25", "2026-09", false), registered(2, "2026-08-25", "2026-08", false));

	@Mock
	private LifecareErrandService errandServiceMock;

	@Mock
	private LifecareIntegratorIntegration lifecareIntegratorIntegrationMock;

	@InjectMocks
	private LifecareSectionStatusService service;

	private LifecareErrand errand(final Integer serviceId, final Integer calculationId, final Integer decisionId, final Integer year, final Integer month) {
		final var errand = new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, serviceId, calculationId, decisionId, null, year, month);
		when(errandServiceMock.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(errand);
		return errand;
	}

	@Test
	void checksEachSectionByItsStateInLifecare() {
		errand(1, 31, 98, 2026, 9);
		when(lifecareIntegratorIntegrationMock.listLatestCalculations(ERRAND_ID, 1)).thenReturn(tree(CALCULATIONS));
		when(lifecareIntegratorIntegrationMock.readRegisteredPayments(MUNICIPALITY_ID, ERRAND_ID, 1)).thenReturn(PAYMENTS);

		assertThat(service.read(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEqualTo(new LifecareSectionStatus(true, true, true));
	}

	@Test
	void leavesABerakningStillBeingWorkedOnABeslutNotYetSavedAndAnotherMonthUnchecked() {
		errand(1, 29, null, 2026, 10);
		when(lifecareIntegratorIntegrationMock.listLatestCalculations(ERRAND_ID, 1)).thenReturn(tree(CALCULATIONS));
		when(lifecareIntegratorIntegrationMock.readRegisteredPayments(MUNICIPALITY_ID, ERRAND_ID, 1)).thenReturn(PAYMENTS);

		assertThat(service.read(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEqualTo(new LifecareSectionStatus(false, false, false));
	}

	@Test
	void doesNotCountAMakuleradUtbetalningOrOneForAnotherMonth() {
		errand(1, null, null, 2026, 9);
		when(lifecareIntegratorIntegrationMock.readRegisteredPayments(MUNICIPALITY_ID, ERRAND_ID, 1)).thenReturn(List.of(registered(1, "2026-09-25", "2026-09", true), new RegisteredPayment().id(3).payDate("2026-09-25")));

		assertThat(service.read(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID).paymentRegistered()).isFalse();
	}

	@Test
	void countsAnUtbetalningWithoutACancelledFlagAsStanding() {
		errand(1, null, null, 2026, 9);
		when(lifecareIntegratorIntegrationMock.readRegisteredPayments(MUNICIPALITY_ID, ERRAND_ID, 1)).thenReturn(List.of(new RegisteredPayment().id(4).payDate("2026-09-25").concernedMonth("2026-09")));

		assertThat(service.read(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID).paymentRegistered()).isTrue();
	}

	@Test
	void leavesACheckOffWhenLifecareCannotBeReadWithoutFailingTheOthers() {
		errand(1, 31, 98, 2026, 9);
		when(lifecareIntegratorIntegrationMock.listLatestCalculations(ERRAND_ID, 1)).thenThrow(Problem.valueOf(BAD_GATEWAY, "Lifecare down"));
		when(lifecareIntegratorIntegrationMock.readRegisteredPayments(MUNICIPALITY_ID, ERRAND_ID, 1)).thenReturn(PAYMENTS);

		assertThat(service.read(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEqualTo(new LifecareSectionStatus(false, true, true));
	}

	@Test
	void readsNothingFromLifecareWithoutInsatsOrMonth() {
		errand(null, 31, 98, null, null);

		assertThat(service.read(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEqualTo(new LifecareSectionStatus(false, true, false));
		verifyNoInteractions(lifecareIntegratorIntegrationMock);
	}

	@Test
	void readsNoUtbetalningarWithoutAMonth() {
		errand(1, null, null, 2026, null);

		assertThat(service.read(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID).paymentRegistered()).isFalse();
		verifyNoInteractions(lifecareIntegratorIntegrationMock);
	}

	private static JsonNode tree(final String json) {
		return JsonMapper.builder().build().readTree(json);
	}
}
