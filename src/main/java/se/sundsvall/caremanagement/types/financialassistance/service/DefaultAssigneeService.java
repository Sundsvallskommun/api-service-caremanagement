package se.sundsvall.caremanagement.types.financialassistance.service;

import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.operaton.service.ProcessService;

import static java.util.Optional.ofNullable;

@Service
public class DefaultAssigneeService {

	static final String DECISION_KEY = "Decision_defaultAssignee";
	static final String VAR_MUNICIPALITY_ID = "municipalityId";
	private static final String OUTPUT_ASSIGNED_USER_ID = "assignedUserId";

	private static final Logger LOG = LoggerFactory.getLogger(DefaultAssigneeService.class);

	private final ProcessService processService;

	DefaultAssigneeService(final ProcessService processService) {
		this.processService = processService;
	}

	public Optional<String> resolve(final String municipalityId) {
		try {
			final var rows = processService.evaluateDecision(municipalityId, DECISION_KEY, Map.of(VAR_MUNICIPALITY_ID, municipalityId));
			if (rows.isEmpty()) {
				return Optional.empty();
			}
			return ofNullable(rows.getFirst().get(OUTPUT_ASSIGNED_USER_ID))
				.map(Object::toString)
				.map(String::trim)
				.filter(StringUtils::hasText);
		} catch (final RuntimeException e) {
			LOG.warn("Default assignee rules ({}) unavailable — leaving errand unassigned", DECISION_KEY, e);
			return Optional.empty();
		}
	}
}
