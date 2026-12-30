package se.sundsvall.caremanagement.financialaid.integration;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static java.util.Optional.ofNullable;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;

@Component
public class FinancialAidIntegration {

	private static final Logger LOG = LoggerFactory.getLogger(FinancialAidIntegration.class);

	private final FinancialAidClient financialAidClient;

	public FinancialAidIntegration(final FinancialAidClient financialAidClient) {
		this.financialAidClient = financialAidClient;
	}

	public Map<String, Map<String, Object>> getFinancialAidBasis(final String municipalityId, final String personalNumber, final String fromDate, final String toDate) {
		try {
			LOG.debug("Fetching financial-aid basis");
			final var basis = financialAidClient.getFinancialAidBasis(municipalityId, personalNumber, fromDate, toDate);
			LOG.debug("Financial-aid basis fetched");
			return basis;
		} catch (final Exception e) {
			// Never log the exception: a transport failure's message holds the request URL, personal number included.
			throw Problem.valueOf(BAD_GATEWAY, "Error fetching financial-aid basis: %s".formatted(describe(e)));
		}
	}

	private static String describe(final Throwable e) {
		if (e instanceof final ThrowableProblem problem) {
			return ofNullable(problem.getStatus()).map(status -> status.value() + " " + problem.getMessage()).orElseGet(problem::getMessage);
		}
		return e.getClass().getSimpleName();
	}
}
