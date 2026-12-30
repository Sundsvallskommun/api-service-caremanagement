package se.sundsvall.caremanagement.types.financialassistance.service;

import java.util.Collection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.citizen.service.CitizenService;
import se.sundsvall.caremanagement.lifecare.service.LifecareCaseService;

import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

@Component
public class ProtectedIdentityGate {

	private static final Logger LOG = LoggerFactory.getLogger(ProtectedIdentityGate.class);

	private final CitizenService citizenService;
	private final LifecareCaseService lifecareCaseService;

	public ProtectedIdentityGate(final CitizenService citizenService, final LifecareCaseService lifecareCaseService) {
		this.citizenService = citizenService;
		this.lifecareCaseService = lifecareCaseService;
	}

	// Fails closed: an unread flag is no clearance. The protected status leaves this class only as a boolean and is
	// never logged.
	public boolean protectedOrUnknown(final String municipalityId, final String errandId, final Collection<String> partyIds) {
		return partyIds.stream()
			.filter(StringUtils::hasText)
			.distinct()
			.anyMatch(partyId -> citizenProtectedOrUnknown(municipalityId, errandId, partyId)
				|| lifecareProtectedOrUnknown(municipalityId, errandId, partyId));
	}

	private boolean citizenProtectedOrUnknown(final String municipalityId, final String errandId, final String partyId) {
		try {
			return citizenService.hasProtectedIdentity(municipalityId, partyId);
		} catch (final RuntimeException e) {
			logUnknown("citizen", errandId, e);
			return true;
		}
	}

	private boolean lifecareProtectedOrUnknown(final String municipalityId, final String errandId, final String partyId) {
		try {
			return lifecareCaseService.hasProtectedIdentity(municipalityId, errandId, partyId);
		} catch (final RuntimeException e) {
			logUnknown("Lifecare", errandId, e);
			return true;
		}
	}

	// The exception type only: the integrations put the partyId or the personal number in the message.
	private static void logUnknown(final String source, final String errandId, final RuntimeException e) {
		LOG.warn("Could not check protected identity in {} for financial assistance errand {} ({}); the errand is held for manual review",
			source, sanitizeForLogging(errandId), e.getClass().getSimpleName());
	}
}
