package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentFixtures.json;

class LifecarePaymentNodesTest {

	private static final String NODE = """
		{ "text": "a", "number": 3.50, "flag": true, "textFlag": "true", "nothing": null, "list": [1, 2], "object": { "x": 1 } }
		""";

	@Test
	void readsAbsentAndNullFieldsAsNull() {
		final var node = json(NODE);

		assertThat(LifecarePaymentNodes.field(null, "text")).isNull();
		assertThat(LifecarePaymentNodes.text(node, "nothing")).isNull();
		assertThat(LifecarePaymentNodes.text(node, "missing")).isNull();
		assertThat(LifecarePaymentNodes.text(node, "text")).isEqualTo("a");
		assertThat(LifecarePaymentNodes.integer(node, "text")).isNull();
		assertThat(LifecarePaymentNodes.flag(node, "flag")).isTrue();
		assertThat(LifecarePaymentNodes.flag(node, "textFlag")).isFalse();
		assertThat(LifecarePaymentNodes.array(node, "object")).isEmpty();
		assertThat(LifecarePaymentNodes.array(node, "list")).hasSize(2);
		assertThat(LifecarePaymentNodes.copyOf(node.get("list")).size()).isZero();
	}
}
