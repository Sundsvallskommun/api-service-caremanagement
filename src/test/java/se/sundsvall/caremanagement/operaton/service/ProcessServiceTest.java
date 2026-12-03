package se.sundsvall.caremanagement.operaton.service;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.operaton.integration.OperatonClient;
import se.sundsvall.caremanagement.operaton.integration.model.EvaluateDecisionRequest;
import se.sundsvall.caremanagement.operaton.integration.model.EvaluateDecisionResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcessServiceTest {

	private static final String MUNICIPALITY_ID = "2281";

	@Mock
	private OperatonClient operatonClientMock;

	@InjectMocks
	private ProcessService service;

	@Test
	void evaluateDecisionReturnsResultRows() {
		when(operatonClientMock.evaluateDecision(eq(MUNICIPALITY_ID), eq("Decision_x"), any(EvaluateDecisionRequest.class)))
			.thenReturn(new EvaluateDecisionResponse(List.of(Map.of("out", "v"))));

		assertThat(service.evaluateDecision(MUNICIPALITY_ID, "Decision_x", Map.of("in", 1))).containsExactly(Map.of("out", "v"));

		final ArgumentCaptor<EvaluateDecisionRequest> captor = ArgumentCaptor.forClass(EvaluateDecisionRequest.class);
		verify(operatonClientMock).evaluateDecision(eq(MUNICIPALITY_ID), eq("Decision_x"), captor.capture());
		assertThat(captor.getValue().variables()).containsEntry("in", 1);
	}

	@Test
	void evaluateDecisionReturnsEmptyWhenResponseNullOrNoVariables() {
		when(operatonClientMock.evaluateDecision(eq(MUNICIPALITY_ID), eq("Decision_x"), any(EvaluateDecisionRequest.class))).thenReturn(null);

		assertThat(service.evaluateDecision(MUNICIPALITY_ID, "Decision_x", null)).isEmpty();

		final ArgumentCaptor<EvaluateDecisionRequest> captor = ArgumentCaptor.forClass(EvaluateDecisionRequest.class);
		verify(operatonClientMock).evaluateDecision(eq(MUNICIPALITY_ID), eq("Decision_x"), captor.capture());
		assertThat(captor.getValue().variables()).isEmpty();
	}
}
