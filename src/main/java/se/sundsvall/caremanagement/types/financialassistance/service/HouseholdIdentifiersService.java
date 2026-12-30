package se.sundsvall.caremanagement.types.financialassistance.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.citizen.service.CitizenService;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.stakeholders.api.model.Stakeholder;
import se.sundsvall.caremanagement.stakeholders.service.StakeholderService;
import se.sundsvall.caremanagement.types.financialassistance.api.model.HouseholdChild;
import se.sundsvall.caremanagement.types.financialassistance.api.model.HouseholdIdentifiers;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaChild;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaPerson;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;

import static java.util.Optional.ofNullable;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.ROLE_APPLICANT;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.ROLE_CO_APPLICANT;

@Service
public class HouseholdIdentifiersService {

	private final ErrandService errandService;
	private final StakeholderService stakeholderService;
	private final FinancialAssistanceRepository financialAssistanceRepository;
	private final CitizenService citizenService;

	HouseholdIdentifiersService(final ErrandService errandService, final StakeholderService stakeholderService,
		final FinancialAssistanceRepository financialAssistanceRepository, final CitizenService citizenService) {
		this.errandService = errandService;
		this.stakeholderService = stakeholderService;
		this.financialAssistanceRepository = financialAssistanceRepository;
		this.citizenService = citizenService;
	}

	@Transactional(readOnly = true)
	public HouseholdIdentifiers get(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.readErrand(municipalityId, namespace, errandId);

		final var stakeholders = stakeholderService.readAll(municipalityId, namespace, errandId);
		final var errandData = financialAssistanceRepository.findByErrandId(errandId);
		final var persons = errandData.map(FinancialAssistanceEntity::getPersons).orElse(List.of());

		return new HouseholdIdentifiers(
			errand.getErrandNumber(),
			resolvePersonalNumber(municipalityId, stakeholders, persons, ROLE_APPLICANT),
			resolvePersonalNumber(municipalityId, stakeholders, persons, ROLE_CO_APPLICANT),
			children(municipalityId, errandData.map(FinancialAssistanceEntity::getChildren).orElse(List.of())));
	}

	private List<HouseholdChild> children(final String municipalityId, final List<FaChild> children) {
		return ofNullable(children).orElseGet(List::of).stream()
			.map(FaChild::getPartyId)
			.filter(StringUtils::hasText)
			.distinct()
			.map(partyId -> new HouseholdChild(partyId, citizenService.getPersonalNumber(municipalityId, partyId).orElse(null)))
			.toList();
	}

	private String resolvePersonalNumber(final String municipalityId, final List<Stakeholder> stakeholders, final List<FaPerson> persons, final String role) {
		return HouseholdPartyService.resolvePartyId(stakeholders, persons, role)
			.flatMap(partyId -> citizenService.getPersonalNumber(municipalityId, partyId))
			.orElse(null);
	}
}
