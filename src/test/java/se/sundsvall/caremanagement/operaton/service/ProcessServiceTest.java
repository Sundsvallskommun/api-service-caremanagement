package se.sundsvall.caremanagement.operaton.service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.operaton.integration.OperatonClient;
import se.sundsvall.caremanagement.operaton.integration.configuration.OperatonProperties;
import se.sundsvall.caremanagement.operaton.integration.model.EvaluateDecisionRequest;
import se.sundsvall.caremanagement.operaton.integration.model.TypedValue;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcessServiceTest {

	private static final String MUNICIPALITY_ID = "2281";

	@Mock
	private OperatonClient operatonClientMock;

	@Test
	void evaluateDecisionSendsTypedVariablesAndReturnsTheOutputValues() {
		final var service = new ProcessService(operatonClientMock, new OperatonProperties(5, 30, null));
		final var variables = new LinkedHashMap<String, Object>();
		variables.put("text", "a");
		variables.put("flag", true);
		variables.put("count", 2);
		variables.put("big", 3L);
		variables.put("amount", new BigDecimal("150.50"));
		variables.put("ratio", 0.5);
		variables.put("none", null);
		final var row = new LinkedHashMap<String, TypedValue>();
		row.put("out", new TypedValue("high", "String"));
		row.put("empty", null);
		when(operatonClientMock.evaluateDecision(eq("Decision_x"), any(EvaluateDecisionRequest.class))).thenReturn(List.of(row));

		final var rows = service.evaluateDecision(MUNICIPALITY_ID, "Decision_x", variables);

		assertThat(rows).hasSize(1);
		assertThat(rows.getFirst()).containsEntry("out", "high").containsEntry("empty", null).hasSize(2);
		final ArgumentCaptor<EvaluateDecisionRequest> captor = ArgumentCaptor.forClass(EvaluateDecisionRequest.class);
		verify(operatonClientMock).evaluateDecision(eq("Decision_x"), captor.capture());
		assertThat(captor.getValue().variables()).containsExactly(
			Map.entry("text", new TypedValue("a", "String")),
			Map.entry("flag", new TypedValue(true, "Boolean")),
			Map.entry("count", new TypedValue(2, "Integer")),
			Map.entry("big", new TypedValue(3L, "Long")),
			Map.entry("amount", new TypedValue(150.5, "Double")),
			Map.entry("ratio", new TypedValue(0.5, "Double")),
			Map.entry("none", new TypedValue(null, "Null")));
	}

	@Test
	void evaluateDecisionUsesTheTenantWhenOneIsSet() {
		final var service = new ProcessService(operatonClientMock, new OperatonProperties(5, 30, "DRAKEL"));
		when(operatonClientMock.evaluateDecisionForTenant(eq("Decision_x"), eq("DRAKEL"), any(EvaluateDecisionRequest.class)))
			.thenReturn(List.of(Map.of("out", new TypedValue(1, "Integer"))));

		assertThat(service.evaluateDecision(MUNICIPALITY_ID, "Decision_x", Map.of())).containsExactly(Map.of("out", 1));
	}

	@Test
	void evaluateDecisionIsEmptyWithoutAnAnswer() {
		final var service = new ProcessService(operatonClientMock, new OperatonProperties(5, 30, ""));
		when(operatonClientMock.evaluateDecision(eq("Decision_x"), any(EvaluateDecisionRequest.class))).thenReturn(null);

		assertThat(service.evaluateDecision(MUNICIPALITY_ID, "Decision_x", null)).isEmpty();
	}

	@Test
	void evaluateDecisionRefusesAVariableOperatonHasNoTypeFor() {
		final var service = new ProcessService(operatonClientMock, new OperatonProperties(5, 30, null));

		assertThatThrownBy(() -> service.evaluateDecision(MUNICIPALITY_ID, "Decision_x", Map.of("when", new Object())))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessage("No Operaton type for java.lang.Object");
		verifyNoInteractions(operatonClientMock);
	}
}
