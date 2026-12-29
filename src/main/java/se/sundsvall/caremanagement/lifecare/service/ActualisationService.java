package se.sundsvall.caremanagement.lifecare.service;

import generated.se.sundsvall.lifecareintegrator.Actualisation;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.lifecare.service.mapper.ActualisationAssembler;
import se.sundsvall.caremanagement.lifecare.service.model.ActualisationSummary;

import static se.sundsvall.caremanagement.lifecare.service.mapper.MapperUtil.toText;

/**
 * A person's actualisations (case intakes) in Lifecare FamilyCare: the open financial-assistance service they are
 * filed against, the actualisations listed, and a document uploaded onto one. pw-drakel creates the actualisation.
 */
@Service
@EnableConfigurationProperties(ActualisationProperties.class)
public class ActualisationService {

	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;
	private final ActualisationProperties actualisationProperties;

	public ActualisationService(final LifecareIntegratorIntegration lifecareIntegratorIntegration, final ActualisationProperties actualisationProperties) {
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
		this.actualisationProperties = actualisationProperties;
	}

	/**
	 * The person's open financial-assistance service (insats) id in Lifecare — the key Lifecare's own case reads take
	 * (reminders, jobbstimulans, document proposals). Chosen by the configured actualisation type's accepted service
	 * types, see {@link ActualisationAssembler#linkedServiceId}.
	 *
	 * @param  partyId the person's partyId
	 * @return         the service id, or empty when the person has no open EB insats
	 */
	public Optional<Integer> findFinancialAssistanceServiceId(final String municipalityId, final String errandId, final String partyId) {
		final var proposal = lifecareIntegratorIntegration.getActualisationProposal(municipalityId, errandId, partyId);
		return ActualisationAssembler.linkedServiceId(proposal, actualisationProperties);
	}

	/**
	 * List the actualisations (case intakes) registered on a person in the given period, mapped to the privacy-safe
	 * {@link ActualisationSummary} projection (the personal identity number is dropped). The dates bound the Lifecare query
	 * and are
	 * formatted as ISO local dates.
	 *
	 * @param  partyId  the person's partyId (the actualisation owner)
	 * @param  fromDate the inclusive start of the listing period
	 * @param  toDate   the inclusive end of the listing period
	 * @return          the person's actualisations in the period (newest-first as Lifecare returns them)
	 */
	public List<ActualisationSummary> listActualisations(final String municipalityId, final String errandId, final String partyId, final LocalDate fromDate, final LocalDate toDate) {
		return lifecareIntegratorIntegration.getActualisations(municipalityId, errandId, partyId, fromDate, toDate).stream()
			.map(ActualisationService::toSummary)
			.toList();
	}

	private static ActualisationSummary toSummary(final Actualisation dto) {
		return new ActualisationSummary(dto.getId(), dto.getType(), dto.getName(), toText(dto.getDate()), dto.getReason(), dto.getRegards(),
			dto.getFromWho(), dto.getCaseworker(), dto.getOrganization(), dto.getStatus(), dto.getInvestigationId(), dto.getServiceId(), dto.getDecisionId());
	}

	/**
	 * Upload a generated PDF and bind it to an existing Lifecare actualisation (the document write-back used by the
	 * conversation-archiving job). The file is sent as {@code application/pdf}.
	 *
	 * @param partyId         the person the actualisation is about; the integrator refuses an actualisation not theirs
	 * @param actualisationId the Lifecare actualisation the document is bound to
	 * @param attachment      the document's type codes, title, sender and PDF content
	 */
	public void uploadAttachment(final String municipalityId, final String errandId, final String partyId, final Integer actualisationId, final AttachmentUpload attachment) {
		lifecareIntegratorIntegration.postActualisationAttachment(municipalityId, errandId, partyId, actualisationId, attachment);
	}
}
