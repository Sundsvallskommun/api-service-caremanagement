package se.sundsvall.caremanagement.eventlog.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import se.sundsvall.caremanagement.eventlog.integration.db.model.ErrandEventEntity;
import se.sundsvall.caremanagement.eventlog.service.ErrandEventService;
import se.sundsvall.dept44.requestid.RequestId;
import se.sundsvall.dept44.support.Identifier;

import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

@Component
class ErrandEventInterceptor implements HandlerInterceptor {

	private static final Logger LOG = LoggerFactory.getLogger(ErrandEventInterceptor.class);

	private static final Pattern UUID_SEGMENT = Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");
	private static final Pattern NUMERIC_SEGMENT = Pattern.compile("^\\d+$");

	private static final String ERRANDS_SEGMENT = "errands";
	private static final String PROCESSES_SEGMENT = "processes";
	private static final String DEFAULT_TARGET = "errand";
	private static final String SEARCH_TARGET = "errands/search";

	private static final Set<String> NON_AUDITED_TARGETS = Set.of("events", "messages/unread-count", "messages/read");

	private static boolean isNonAudited(final String target) {
		return NON_AUDITED_TARGETS.contains(target) || target.endsWith("/count");
	}

	// A served SSBTEK read has already logged itself; a refused one gets this interceptor's row.
	private static final Set<String> SELF_LOGGED_TARGETS = Set.of("financial-assistance/ssbtek");

	private static boolean isSelfLogged(final String target, final int status) {
		return SELF_LOGGED_TARGETS.contains(target) && HttpStatusCode.valueOf(status).is2xxSuccessful();
	}

	private static boolean isProcessReport(final String method, final String[] parts, final int errandIdIndex) {
		return "PUT".equals(method) && parts.length > errandIdIndex + 2 && PROCESSES_SEGMENT.equals(parts[errandIdIndex + 1]);
	}

	private final ErrandEventService service;

	ErrandEventInterceptor(final ErrandEventService service) {
		this.service = service;
	}

	@Override
	public void afterCompletion(final HttpServletRequest request, final HttpServletResponse response, final Object handler, @Nullable final Exception ex) {
		try {
			recordEvent(request, response);
		} catch (final Exception e) {
			// An audit write must never break the request the caller already completed.
			LOG.warn("Failed to record errand event for {} {}", sanitizeForLogging(request.getMethod()), sanitizeForLogging(request.getRequestURI()), e);
		}
	}

	private void recordEvent(final HttpServletRequest request, final HttpServletResponse response) {
		final var action = actionFor(request.getMethod());
		if (action == null) {
			return;
		}

		// path: ["", municipalityId, namespace, "errands", ...]
		final var parts = request.getRequestURI().split("/");
		if (parts.length < 4 || !ERRANDS_SEGMENT.equals(parts[3])) {
			return;
		}

		final var errandIdIndex = indexOfFirstUuid(parts);
		if (errandIdIndex < 0) {
			recordSearchHits(request, response, parts, action);
			return;
		}

		final var target = deriveTarget(parts, errandIdIndex);
		if (isNonAudited(target) || isProcessReport(request.getMethod(), parts, errandIdIndex) || isSelfLogged(target, response.getStatus())) {
			return;
		}

		final var identifier = Optional.ofNullable(Identifier.get());
		final var description = ErrandEventDescriber.describe(request.getMethod(), tailSegments(parts, errandIdIndex), hasItemId(parts, errandIdIndex));

		service.recordEvent(ErrandEventEntity.create()
			.withErrandId(parts[errandIdIndex])
			.withMunicipalityId(parts[1])
			.withNamespace(parts[2])
			.withSource("HTTP")
			.withAction(action)
			.withTarget(target)
			.withDescription(description)
			.withHttpMethod(request.getMethod())
			.withRequestPath(request.getRequestURI())
			.withActor(identifier.map(Identifier::getValue).orElse(null))
			.withActorType(identifier.map(Identifier::getTypeString).orElse(null))
			.withRequestId(RequestId.get())
			.withStatusCode(response.getStatus()));
	}

	// The business rules require a row for every search hit the user saw, on the errand and with the actor.
	private void recordSearchHits(final HttpServletRequest request, final HttpServletResponse response, final String[] parts, final String action) {
		if (!(request.getAttribute(SearchHitsCollector.SEARCH_HITS_ATTRIBUTE) instanceof final List<?> hits) || hits.isEmpty()) {
			return;
		}

		final var identifier = Optional.ofNullable(Identifier.get());
		final var description = "Såg ärendet i en sökträfflista (%d träffar)".formatted(hits.size());

		service.recordEvents(hits.stream()
			.filter(String.class::isInstance)
			.map(String.class::cast)
			.map(errandId -> ErrandEventEntity.create()
				.withErrandId(errandId)
				.withMunicipalityId(parts[1])
				.withNamespace(parts[2])
				.withSource("HTTP")
				.withAction(action)
				.withTarget(SEARCH_TARGET)
				.withDescription(description)
				.withHttpMethod(request.getMethod())
				.withRequestPath(request.getRequestURI())
				.withActor(identifier.map(Identifier::getValue).orElse(null))
				.withActorType(identifier.map(Identifier::getTypeString).orElse(null))
				.withRequestId(RequestId.get())
				.withStatusCode(response.getStatus()))
			.toList());
	}

	private static int indexOfFirstUuid(final String[] parts) {
		for (var i = 4; i < parts.length; i++) {
			if (UUID_SEGMENT.matcher(parts[i]).matches()) {
				return i;
			}
		}
		return -1;
	}

	private static String deriveTarget(final String[] parts, final int errandIdIndex) {
		final var segments = new ArrayList<String>();
		for (var i = 4; i < parts.length; i++) {
			if (i == errandIdIndex) {
				continue;
			}
			final var segment = parts[i];
			if (!segment.isBlank() && !isIdLike(segment)) {
				segments.add(segment);
			}
		}
		if (segments.isEmpty()) {
			return DEFAULT_TARGET;
		}
		return String.join("/", segments);
	}

	private static boolean isIdLike(final String segment) {
		return UUID_SEGMENT.matcher(segment).matches() || NUMERIC_SEGMENT.matcher(segment).matches();
	}

	private static List<String> tailSegments(final String[] parts, final int errandIdIndex) {
		final var tail = new ArrayList<String>();
		for (var i = errandIdIndex + 1; i < parts.length; i++) {
			if (!parts[i].isBlank() && !isIdLike(parts[i])) {
				tail.add(parts[i]);
			}
		}
		return tail;
	}

	private static boolean hasItemId(final String[] parts, final int errandIdIndex) {
		for (var i = errandIdIndex + 1; i < parts.length; i++) {
			if (isIdLike(parts[i])) {
				return true;
			}
		}
		return false;
	}

	@Nullable
	private static String actionFor(final String method) {
		return switch (method) {
			case "GET" -> "READ";
			case "POST" -> "CREATE";
			case "PUT", "PATCH" -> "UPDATE";
			case "DELETE" -> "DELETE";
			default -> null;
		};
	}
}
