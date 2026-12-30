package se.sundsvall.caremanagement.citizen.service;

import java.util.Optional;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.citizen.integration.CitizenClient;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static java.util.Optional.ofNullable;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.util.StringUtils.hasText;

@Service
public class CitizenService {

	private static final String FLAG_NOT_SET = "N";

	private final CitizenClient citizenClient;

	CitizenService(final CitizenClient citizenClient) {
		this.citizenClient = citizenClient;
	}

	public Optional<String> getPersonalNumber(final String municipalityId, final String partyId) {
		try {
			return Optional.ofNullable(citizenClient.getPersonNumber(municipalityId, partyId)).filter(value -> hasText(value));
		} catch (final ThrowableProblem problem) {
			if (isNotFound(problem)) {
				return Optional.empty();
			}
			throw problem;
		}
	}

	/** Citizen v3 sends "N" for an unset flag. Fails closed: no record (204) counts as protected. */
	public boolean hasProtectedIdentity(final String municipalityId, final String partyId) {
		return Optional.ofNullable(citizenClient.getCitizen(municipalityId, partyId, false))
			.map(citizen -> isSet(citizen.getClassified()) || isSet(citizen.getProtectedNR()))
			.orElse(true);
	}

	private static boolean isNotFound(final ThrowableProblem problem) {
		return ofNullable(problem.getStatus())
			.map(status -> NOT_FOUND.value() == status.value())
			.orElse(false);
	}

	private static boolean isSet(final String flag) {
		return hasText(flag) && !FLAG_NOT_SET.equalsIgnoreCase(flag.strip());
	}
}
