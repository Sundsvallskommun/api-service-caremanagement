package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import java.util.List;
import java.util.Optional;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;

/**
 * Small readers over the JSON trees Lifecare's jobbstimulans endpoints answer with.
 *
 * <p>
 * Lifecare's objects are read field by field rather than bound to types, because every write sends Lifecare's own
 * object back with a few fields changed. A field that is absent or JSON null reads as null throughout.
 * </p>
 */
final class LifecarePaymentNodes {

	static final JsonNodeFactory NODES = JsonNodeFactory.instance;

	private LifecarePaymentNodes() {}

	static JsonNode field(final JsonNode node, final String name) {
		if (node == null) {
			return null;
		}
		final var value = node.get(name);
		if (value == null || value.isNull() || value.isMissingNode()) {
			return null;
		}
		return value;
	}

	static String text(final JsonNode node, final String name) {
		return Optional.ofNullable(field(node, name)).map(JsonNode::asString).orElse(null);
	}

	static Integer integer(final JsonNode node, final String name) {
		return Optional.ofNullable(field(node, name)).filter(JsonNode::isNumber).map(JsonNode::intValue).orElse(null);
	}

	static boolean flag(final JsonNode node, final String name) {
		return Optional.ofNullable(field(node, name)).filter(JsonNode::isBoolean).map(JsonNode::asBoolean).orElse(false);
	}

	static List<JsonNode> array(final JsonNode node, final String name) {
		return Optional.ofNullable(field(node, name)).filter(JsonNode::isArray).map(value -> List.copyOf(value.values())).orElse(List.of());
	}

	static ObjectNode copyOf(final JsonNode node) {
		if (node instanceof final ObjectNode object) {
			return object.deepCopy();
		}
		return NODES.objectNode();
	}

	static ThrowableProblem refuse(final String reason) {
		return Problem.valueOf(UNPROCESSABLE_CONTENT, reason);
	}
}
