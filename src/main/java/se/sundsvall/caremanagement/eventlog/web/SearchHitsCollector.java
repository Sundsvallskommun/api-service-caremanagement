package se.sundsvall.caremanagement.eventlog.web;

import java.util.List;
import java.util.Objects;
import org.springframework.core.MethodParameter;
import org.springframework.core.ResolvableType;
import org.springframework.http.HttpEntity;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.lang.Nullable;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
import se.sundsvall.caremanagement.core.api.model.Errand;
import se.sundsvall.caremanagement.core.api.model.FindErrandsResponse;

import static java.util.Optional.ofNullable;

// The hits are only in the response body, which is gone by afterCompletion, so they are stashed on the request.
@ControllerAdvice
class SearchHitsCollector implements ResponseBodyAdvice<Object> {

	static final String SEARCH_HITS_ATTRIBUTE = SearchHitsCollector.class.getName() + ".searchHits";

	// For a ResponseEntity, Spring passes the handler's return type, so the body type is the HttpEntity's generic.
	@Override
	public boolean supports(final MethodParameter returnType, final Class<? extends org.springframework.http.converter.HttpMessageConverter<?>> converterType) {
		final var type = ResolvableType.forMethodParameter(returnType);
		if (HttpEntity.class.isAssignableFrom(type.toClass())) {
			return FindErrandsResponse.class.isAssignableFrom(type.as(HttpEntity.class).getGeneric(0).toClass());
		}
		return FindErrandsResponse.class.isAssignableFrom(type.toClass());
	}

	@Override
	public Object beforeBodyWrite(@Nullable final Object body, final MethodParameter returnType, final MediaType selectedContentType,
		final Class<? extends org.springframework.http.converter.HttpMessageConverter<?>> selectedConverterType,
		final ServerHttpRequest request, final ServerHttpResponse response) {

		if ((body instanceof final FindErrandsResponse hits) && (request instanceof final ServletServerHttpRequest servletRequest)) {
			servletRequest.getServletRequest().setAttribute(SEARCH_HITS_ATTRIBUTE, errandIds(hits));
		}
		return body;
	}

	private static List<String> errandIds(final FindErrandsResponse hits) {
		return ofNullable(hits.getErrands()).orElseGet(List::of).stream()
			.filter(Objects::nonNull)
			.map(Errand::getId)
			.filter(Objects::nonNull)
			.distinct()
			.toList();
	}
}
