package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import tools.jackson.databind.node.JsonNodeFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LifecareDecisionClientTest {

	private static final String ERRAND_ID = "b82bd8ac-1507-4d9a-958d-369261eecc15";

	@Mock
	private LifecareIntegratorIntegration lifecareIntegratorIntegrationMock;

	@InjectMocks
	private LifecareDecisionClient client;

	@Test
	void readsTheUnderlagForABeslutWithoutANormberakning() {
		final var answer = JsonNodeFactory.instance.objectNode();
		when(lifecareIntegratorIntegrationMock.readDecisionProposal(ERRAND_ID, 22, "", 0)).thenReturn(answer);

		assertThat(client.readProposal(ERRAND_ID, 22)).isSameAs(answer);
	}

	@Test
	void readsTheUnderlagFromANormberakningAsLifecaresCalculationViewAsksForIt() {
		final var answer = JsonNodeFactory.instance.objectNode();
		when(lifecareIntegratorIntegrationMock.readDecisionProposal(ERRAND_ID, 22, "TotalSum", 25)).thenReturn(answer);

		assertThat(client.readProposal(ERRAND_ID, 22, 25)).isSameAs(answer);
	}
}
