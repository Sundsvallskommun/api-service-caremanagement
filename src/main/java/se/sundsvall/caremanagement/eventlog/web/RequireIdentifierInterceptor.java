package se.sundsvall.caremanagement.eventlog.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.support.Identifier;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

// OPTIONS passes: a CORS preflight carries no custom headers.
@Component
class RequireIdentifierInterceptor implements HandlerInterceptor {

	private final boolean required;

	RequireIdentifierInterceptor(@Value("${caremanagement.identifier.required:true}") final boolean required) {
		this.required = required;
	}

	@Override
	public boolean preHandle(final HttpServletRequest request, final HttpServletResponse response, final Object handler) {
		if (!required || "OPTIONS".equals(request.getMethod())) {
			return true;
		}
		if (Identifier.parse(request.getHeader(Identifier.HEADER_NAME)) == null) {
			throw Problem.valueOf(BAD_REQUEST, "Missing or malformed required header '" + Identifier.HEADER_NAME
				+ "' — expected e.g. 'joe001doe; type=adAccount' or '<uuid>; type=partyId'");
		}
		return true;
	}
}
