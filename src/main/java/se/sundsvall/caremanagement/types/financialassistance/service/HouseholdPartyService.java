package se.sundsvall.caremanagement.types.financialassistance.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.stakeholders.api.model.Stakeholder;
import se.sundsvall.caremanagement.stakeholders.service.StakeholderService;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaChild;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaPerson;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;

import static java.util.Optional.ofNullable;
import static org.springframework.util.StringUtils.hasText;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.ROLE_APPLICANT;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.ROLE_CO_APPLICANT;

@Service
public class HouseholdPartyService {

	private final StakeholderService stakeholderService;
	private final FinancialAssistanceRepository financialAssistanceRepository;

	HouseholdPartyService(final StakeholderService stakeholderService, final FinancialAssistanceRepository financialAssistanceRepository) {
		this.stakeholderService = stakeholderService;
		this.financialAssistanceRepository = financialAssistanceRepository;
	}

	public record Household(Optional<String> applicantPartyId, boolean coApplicantPresent, Optional<FaPerson> applicantPerson, Optional<String> applicantName) {
	}

	@Transactional(readOnly = true)
	public Household household(final String municipalityId, final String namespace, final String errandId) {
		final var stakeholders = stakeholderService.readAll(municipalityId, namespace, errandId);
		final var persons = financialAssistanceRepository.findByErrandId(errandId)
			.map(FinancialAssistanceEntity::getPersons)
			.orElse(List.of());

		final var applicantPartyId = resolvePartyId(stakeholders, persons, ROLE_APPLICANT);
		final var coApplicantPresent = resolvePartyId(stakeholders, persons, ROLE_CO_APPLICANT).isPresent();
		final var applicantPerson = persons.stream()
			.filter(person -> ROLE_APPLICANT.equals(person.getRole()))
			.findFirst();
		final var applicantName = stakeholders.stream()
			.filter(stakeholder -> ROLE_APPLICANT.equals(stakeholder.getRole()))
			.map(HouseholdPartyService::displayName)
			.filter(Optional::isPresent)
			.map(Optional::get)
			.findFirst();

		return new Household(applicantPartyId, coApplicantPresent, applicantPerson, applicantName);
	}

	static Map<String, String> childNames(final FinancialAssistanceEntity errand) {
		return ofNullable(errand)
			.map(FinancialAssistanceEntity::getChildren)
			.orElseGet(List::of)
			.stream()
			.filter(child -> hasText(child.getPartyId()))
			.collect(Collectors.toMap(FaChild::getPartyId, child -> ofNullable(child.getFirstName()).orElse(""), (first, duplicate) -> first));
	}

	// The stakeholder first, the application's person row as fallback: some intake flows fill only one of the two.
	static Optional<String> resolvePartyId(final List<Stakeholder> stakeholders, final List<FaPerson> persons, final String role) {
		return stakeholders.stream()
			.filter(stakeholder -> role.equals(stakeholder.getRole()))
			.map(Stakeholder::getExternalId)
			.filter(StringUtils::hasText)
			.findFirst()
			.or(() -> persons.stream()
				.filter(person -> role.equals(person.getRole()))
				.map(FaPerson::getPartyId)
				.filter(StringUtils::hasText)
				.findFirst());
	}

	@Transactional(readOnly = true)
	// Local data only, so the daily prepare cannot be failed by the citizen register.
	public boolean coApplicantPresent(final String municipalityId, final String namespace, final String errandId) {
		final var persons = financialAssistanceRepository.findByErrandId(errandId)
			.map(FinancialAssistanceEntity::getPersons)
			.orElse(List.of());
		return resolvePartyId(stakeholderService.readAll(municipalityId, namespace, errandId), persons, ROLE_CO_APPLICANT).isPresent();
	}

	private static Optional<String> displayName(final Stakeholder stakeholder) {
		final var name = (ofNullable(stakeholder.getFirstName()).orElse("") + " " + ofNullable(stakeholder.getLastName()).orElse("")).trim();
		if (hasText(name)) {
			return Optional.of(name);
		}
		return Optional.empty();
	}
}
