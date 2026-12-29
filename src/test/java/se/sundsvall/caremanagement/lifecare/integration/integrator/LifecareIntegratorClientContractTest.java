package se.sundsvall.caremanagement.lifecare.integration.integrator;

import java.io.IOException;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.yaml.snakeyaml.Yaml;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every call the lifecare-integrator client makes is one of lifecare-integrator's resources, as its OpenAPI spec in the
 * repo describes them: the method, the path, the parameters and whether it takes a body.
 */
class LifecareIntegratorClientContractTest {

	private static final String PREFIX = "/{municipalityId}/";

	/** Each client method and the resource it calls. */
	private static final Map<String, String> EXPECTED = Map.ofEntries(
		Map.entry("getPerson", "GET person"),
		Map.entry("getCalculations", "GET calculations"),
		Map.entry("getCalculationProposal", "GET calculations/proposal"),
		Map.entry("getDecisions", "GET decisions"),
		Map.entry("getPayments", "GET payments"),
		Map.entry("getActualisations", "GET actualisations"),
		Map.entry("getDocuments", "GET documents"),
		Map.entry("getDocumentContent", "GET documents/{documentId}/content"),
		Map.entry("getActualisationProposal", "GET actualisations/proposal"),
		Map.entry("createCalculation", "POST calculations"),
		Map.entry("addActualisationAttachment", "POST actualisations/{actualisationId}/attachments"),
		Map.entry("getPaymentOptions", "GET family-care/services/{serviceId}/payments/options"),
		Map.entry("getRegisteredPayments", "GET family-care/services/{serviceId}/payments"),
		Map.entry("registerPayment", "POST family-care/services/{serviceId}/payments"),
		Map.entry("listReminders", "GET professional-web/services/{serviceId}/reminders"),
		Map.entry("readReminderProposal", "GET professional-web/services/{serviceId}/reminders/proposal"),
		Map.entry("readReminder", "GET professional-web/reminders/{reminderId}"),
		Map.entry("createReminder", "POST professional-web/reminders"),
		Map.entry("updateReminder", "PUT professional-web/reminders/{reminderId}"),
		Map.entry("removeReminder", "DELETE professional-web/reminders/{reminderId}"),
		Map.entry("readJobStimulus", "GET professional-web/services/{serviceId}/job-stimulus"),
		Map.entry("readJobStimulusEndDate", "GET professional-web/job-stimulus/end-date"),
		Map.entry("saveJobStimulus", "POST professional-web/job-stimulus"),
		Map.entry("readDecisionProposal", "GET professional-web/services/{serviceId}/decisions/proposal"),
		Map.entry("readDecisionReasons", "GET professional-web/decision-codes/{decisionCode}/reasons"),
		Map.entry("readDecision", "GET professional-web/decisions/{decisionId}"),
		Map.entry("createDecision", "POST professional-web/services/{serviceId}/decisions"),
		Map.entry("updateDecision", "PUT professional-web/decisions/{decisionId}"),
		Map.entry("readCalculationProposal", "GET professional-web/services/{serviceId}/calculations/proposal"),
		Map.entry("listLatestCalculations", "GET professional-web/services/{serviceId}/calculations/latest"),
		Map.entry("readCalculation", "GET professional-web/calculations/{calculationId}"),
		Map.entry("readCalculationForEdit", "GET professional-web/calculations/{calculationId}/edit"),
		Map.entry("placePersons", "POST professional-web/calculations/place-persons"),
		Map.entry("readAmount", "POST professional-web/calculations/amount"),
		Map.entry("readSharedCost", "POST professional-web/calculations/shared-cost"),
		Map.entry("readJobStimuliForCalculation", "POST professional-web/calculations/job-stimuli"),
		Map.entry("createServiceCalculation", "POST professional-web/services/{serviceId}/calculations"),
		Map.entry("updateCalculation", "PUT professional-web/calculations/{calculationId}"),
		Map.entry("deleteCalculation", "DELETE professional-web/calculations/{calculationId}"),
		Map.entry("listDocuments", "GET professional-web/persons/{partyId}/documents"),
		Map.entry("readJournalNote", "GET professional-web/journal-notes/{id}"),
		Map.entry("readJournalNoteForEdit", "GET professional-web/journal-notes/{id}/edit"),
		Map.entry("readDocument", "GET professional-web/documents/{id}"),
		Map.entry("readDocumentForEdit", "GET professional-web/documents/{id}/edit"),
		Map.entry("readJournalNoteProposal", "GET professional-web/services/{serviceId}/journal-notes/proposal"),
		Map.entry("readDocumentProposal", "GET professional-web/services/{serviceId}/documents/proposal"),
		Map.entry("createJournalNote", "POST professional-web/journal-notes"),
		Map.entry("createDocument", "POST professional-web/documents"),
		Map.entry("updateJournalNote", "PUT professional-web/journal-notes/{id}"),
		Map.entry("updateDocument", "PUT professional-web/documents/{id}"),
		Map.entry("printDecision", "GET professional-web/decisions/{decisionId}/pdf"),
		Map.entry("printDocument", "GET professional-web/documents/{id}/pdf"),
		Map.entry("printCalculation", "GET professional-web/calculations/{calculationId}/pdf"));

	private static Map<String, Object> paths;

	@BeforeAll
	@SuppressWarnings("unchecked")
	static void readSpec() throws IOException {
		try (var spec = new ClassPathResource("integrations/lifecare-integrator-api.yaml").getInputStream()) {
			paths = (Map<String, Object>) new Yaml().<Map<String, Object>>load(spec).get("paths");
		}
	}

	@Test
	void eachMethodCallsItsResource() {
		final var actual = new TreeMap<String, String>();
		resourceMethods().forEach(method -> actual.put(method.getName(), verb(method) + " " + path(method).substring(PREFIX.length())));

		assertThat(actual).isEqualTo(new TreeMap<>(EXPECTED));
	}

	@Test
	void thePrintsAskForAPdf() {
		resourceMethods().stream()
			.filter(method -> method.getName().startsWith("print"))
			.forEach(method -> {
				assertThat(method.getAnnotation(GetMapping.class).produces()).as(method.getName()).containsExactly("application/pdf");
				assertThat(method.getReturnType()).as(method.getName()).isEqualTo(byte[].class);
			});
	}

	@Test
	void eachResourceAndItsParametersAreInTheIntegratorsSpec() {
		resourceMethods().forEach(method -> {
			final var operation = operation(method);
			assertThat(operation).as(method.getName()).isNotNull();
			final var specParameters = parameters(operation);
			for (final var parameter : method.getParameters()) {
				parameterName(parameter, PathVariable.class).ifPresent(name -> assertThat(specParameters).as(method.getName()).containsEntry(name, "path"));
				parameterName(parameter, RequestParam.class).ifPresent(name -> assertThat(specParameters).as(method.getName()).containsEntry(name, "query"));
				parameterName(parameter, RequestHeader.class).ifPresent(name -> assertThat(specParameters).as(method.getName()).containsEntry(name, "header"));
			}
		});
	}

	@Test
	void eachParameterTheSpecRequiresIsOnTheMethod() {
		resourceMethods().forEach(method -> assertThat(methodParameters(method)).as(method.getName()).containsAllEntriesOf(requiredParameters(operation(method))));
	}

	@Test
	void eachMethodSendsTheReferenceTheSpecTakes() {
		resourceMethods().forEach(method -> {
			assertThat(methodParameters(method)).as(method.getName()).containsEntry("X-Reference", "header");
			assertThat(parameters(operation(method))).as(method.getName()).containsEntry("X-Reference", "header");
		});
	}

	@Test
	void aMethodSendsABodyExactlyWhereTheSpecTakesOne() {
		resourceMethods().forEach(method -> {
			final var sendsBody = Arrays.stream(method.getParameters()).anyMatch(parameter -> parameter.isAnnotationPresent(RequestBody.class) || parameter.isAnnotationPresent(RequestPart.class));
			assertThat(sendsBody).as(method.getName()).isEqualTo(operation(method).containsKey("requestBody"));
		});
	}

	private static List<Method> resourceMethods() {
		return Arrays.stream(LifecareIntegratorClient.class.getDeclaredMethods()).toList();
	}

	@SuppressWarnings("unchecked")
	private static Map<String, Object> operation(final Method method) {
		final var path = (Map<String, Object>) paths.get(path(method));
		if (path == null) {
			return null;
		}
		return (Map<String, Object>) path.get(verb(method).toLowerCase());
	}

	@SuppressWarnings("unchecked")
	private static Map<String, String> parameters(final Map<String, Object> operation) {
		final var result = new TreeMap<String, String>();
		((List<Map<String, Object>>) operation.getOrDefault("parameters", List.of()))
			.forEach(parameter -> result.put((String) parameter.get("name"), (String) parameter.get("in")));
		return result;
	}

	/** The parameters the spec requires, X-Sent-By among them, which each method sends as a header. */
	@SuppressWarnings("unchecked")
	private static Map<String, String> requiredParameters(final Map<String, Object> operation) {
		final var result = new TreeMap<String, String>();
		((List<Map<String, Object>>) operation.getOrDefault("parameters", List.of())).stream()
			.filter(parameter -> Boolean.TRUE.equals(parameter.get("required")))
			.forEach(parameter -> result.put((String) parameter.get("name"), (String) parameter.get("in")));
		return result;
	}

	private static Map<String, String> methodParameters(final Method method) {
		final var result = new TreeMap<String, String>();
		for (final var parameter : method.getParameters()) {
			parameterName(parameter, PathVariable.class).ifPresent(name -> result.put(name, "path"));
			parameterName(parameter, RequestParam.class).ifPresent(name -> result.put(name, "query"));
			parameterName(parameter, RequestHeader.class).ifPresent(name -> result.put(name, "header"));
		}
		return result;
	}

	private static Optional<String> parameterName(final Parameter parameter, final Class<? extends Annotation> type) {
		if (!parameter.isAnnotationPresent(type)) {
			return Optional.empty();
		}
		final String value;
		if (type == PathVariable.class) {
			value = parameter.getAnnotation(PathVariable.class).value();
		} else if (type == RequestParam.class) {
			value = parameter.getAnnotation(RequestParam.class).value();
		} else {
			value = parameter.getAnnotation(RequestHeader.class).name();
		}
		if (value.isEmpty()) {
			return Optional.of(parameter.getName());
		}
		return Optional.of(value);
	}

	private static String verb(final Method method) {
		if (method.isAnnotationPresent(GetMapping.class)) {
			return "GET";
		}
		if (method.isAnnotationPresent(PostMapping.class)) {
			return "POST";
		}
		if (method.isAnnotationPresent(PutMapping.class)) {
			return "PUT";
		}
		if (method.isAnnotationPresent(DeleteMapping.class)) {
			return "DELETE";
		}
		throw new IllegalStateException(method.getName() + " has no mapping");
	}

	private static String path(final Method method) {
		return switch (verb(method)) {
			case "GET" -> method.getAnnotation(GetMapping.class).path()[0];
			case "POST" -> method.getAnnotation(PostMapping.class).path()[0];
			case "PUT" -> method.getAnnotation(PutMapping.class).path()[0];
			default -> method.getAnnotation(DeleteMapping.class).path()[0];
		};
	}
}
