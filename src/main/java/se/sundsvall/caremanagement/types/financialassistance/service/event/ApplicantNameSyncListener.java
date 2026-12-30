package se.sundsvall.caremanagement.types.financialassistance.service.event;

import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.core.spi.ErrandQueryService;
import se.sundsvall.caremanagement.stakeholders.api.model.Stakeholder;
import se.sundsvall.caremanagement.stakeholders.service.StakeholderService;
import se.sundsvall.caremanagement.stakeholders.service.event.StakeholderMutated;

import static java.util.stream.Collectors.joining;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.ROLE_APPLICANT;

@Component
class ApplicantNameSyncListener {

	private final ErrandQueryService errandQueryService;
	private final ErrandService errandService;
	private final StakeholderService stakeholderService;

	ApplicantNameSyncListener(final ErrandQueryService errandQueryService, final ErrandService errandService, final StakeholderService stakeholderService) {
		this.errandQueryService = errandQueryService;
		this.errandService = errandService;
		this.stakeholderService = stakeholderService;
	}

	@ApplicationModuleListener
	void syncApplicantName(final StakeholderMutated event) {
		errandQueryService.findErrand(event.municipalityId(), event.namespace(), event.errandId())
			.ifPresent(errand -> {
				final var applicantName = resolveApplicantName(event);
				if (!Objects.equals(errand.getApplicantName(), applicantName)) {
					errandService.updateApplicantName(event.errandId(), applicantName);
				}
			});
	}

	private String resolveApplicantName(final StakeholderMutated event) {
		return stakeholderService.readAll(event.municipalityId(), event.namespace(), event.errandId()).stream()
			.filter(stakeholder -> ROLE_APPLICANT.equals(stakeholder.getRole()))
			.findFirst()
			.map(ApplicantNameSyncListener::toDisplayName)
			.filter(StringUtils::hasText)
			.orElse(null);
	}

	private static String toDisplayName(final Stakeholder stakeholder) {
		if (StringUtils.hasText(stakeholder.getOrganizationName())) {
			return stakeholder.getOrganizationName().trim();
		}
		return Stream.of(stakeholder.getFirstName(), stakeholder.getLastName())
			.filter(StringUtils::hasText)
			.map(String::trim)
			.collect(joining(" "));
	}
}
