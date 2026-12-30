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

@Service
@EnableConfigurationProperties(ActualisationProperties.class)
public class ActualisationService {

	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;
	private final ActualisationProperties actualisationProperties;

	public ActualisationService(final LifecareIntegratorIntegration lifecareIntegratorIntegration, final ActualisationProperties actualisationProperties) {
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
		this.actualisationProperties = actualisationProperties;
	}

	public Optional<Integer> findFinancialAssistanceServiceId(final String municipalityId, final String errandId, final String partyId) {
		final var proposal = lifecareIntegratorIntegration.getActualisationProposal(municipalityId, errandId, partyId);
		return ActualisationAssembler.linkedServiceId(proposal, actualisationProperties);
	}

	public List<ActualisationSummary> listActualisations(final String municipalityId, final String errandId, final String partyId, final LocalDate fromDate, final LocalDate toDate) {
		return lifecareIntegratorIntegration.getActualisations(municipalityId, errandId, partyId, fromDate, toDate).stream()
			.map(ActualisationService::toSummary)
			.toList();
	}

	private static ActualisationSummary toSummary(final Actualisation dto) {
		return new ActualisationSummary(dto.getId(), dto.getType(), dto.getName(), toText(dto.getDate()), dto.getReason(), dto.getRegards(),
			dto.getFromWho(), dto.getCaseworker(), dto.getOrganization(), dto.getStatus(), dto.getInvestigationId(), dto.getServiceId(), dto.getDecisionId());
	}

	public void uploadAttachment(final String municipalityId, final String errandId, final String partyId, final Integer actualisationId, final AttachmentUpload attachment) {
		lifecareIntegratorIntegration.postActualisationAttachment(municipalityId, errandId, partyId, actualisationId, attachment);
	}
}
