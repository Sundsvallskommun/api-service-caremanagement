package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.dept44.problem.Problem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;

@ExtendWith(MockitoExtension.class)
class SurplusCalculationRemoverTest {

	private static final String ERRAND_ID = "b82bd8ac-1507-4d9a-958d-369261eecc15";

	@Mock
	private LifecareIntegratorIntegration lifecareIntegratorIntegrationMock;

	@InjectMocks
	private SurplusCalculationRemover remover;

	@Test
	void removesTheBeräkningFromLifecare() {
		assertThat(remover.remove(ERRAND_ID, 53)).isTrue();

		verify(lifecareIntegratorIntegrationMock).deleteCalculation(ERRAND_ID, 53);
	}

	@Test
	void leavesItWhenLifecareRefuses() {
		doThrow(Problem.valueOf(BAD_GATEWAY, "Lifecare refused")).when(lifecareIntegratorIntegrationMock).deleteCalculation(ERRAND_ID, 53);

		assertThat(remover.remove(ERRAND_ID, 53)).isFalse();
	}

	@Test
	void leavesItWhenLifecareCannotBeReached() {
		doThrow(new IllegalStateException("no session")).when(lifecareIntegratorIntegrationMock).deleteCalculation(ERRAND_ID, 53);

		assertThat(remover.remove(ERRAND_ID, 53)).isFalse();
	}
}
