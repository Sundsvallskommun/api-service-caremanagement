package se.sundsvall.caremanagement.types.financialassistance.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.citizen.service.CitizenService;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.eventlog.spi.FinancialAidAccessLog;
import se.sundsvall.caremanagement.financialaid.integration.FinancialAidIntegration;
import se.sundsvall.caremanagement.stakeholders.service.StakeholderService;
import se.sundsvall.caremanagement.types.financialassistance.api.model.SsbtekBasis;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaChild;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;
import se.sundsvall.caremanagement.types.financialassistance.service.mapper.SsbtekPaymentViewFields;
import se.sundsvall.dept44.problem.Problem;

import static java.time.format.DateTimeFormatter.ISO_LOCAL_DATE;
import static java.util.Optional.ofNullable;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
@Transactional(readOnly = true)
public class FinancialAssistanceSsbtekService {

	// The SSBTEK rule periods: M−2 (comparison), M−1 (control) and M (application).
	private static final int RULE_PERIOD_LOOKBACK_MONTHS = 2;

	private static final String ROLE_CHILD = "CHILD";
	private static final String ACCESS_TARGET = "ssbtek";

	private final ErrandService errandService;
	private final StakeholderService stakeholderService;
	private final FinancialAssistanceRepository financialAssistanceRepository;
	private final CitizenService citizenService;
	private final FinancialAidIntegration financialAidIntegration;
	private final FinancialAidAccessLog accessLog;
	private final Clock clock;

	FinancialAssistanceSsbtekService(final ErrandService errandService, final StakeholderService stakeholderService,
		final FinancialAssistanceRepository financialAssistanceRepository, final CitizenService citizenService, final FinancialAidIntegration financialAidIntegration,
		final FinancialAidAccessLog accessLog, final Clock clock) {
		this.errandService = errandService;
		this.stakeholderService = stakeholderService;
		this.financialAssistanceRepository = financialAssistanceRepository;
		this.citizenService = citizenService;
		this.financialAidIntegration = financialAidIntegration;
		this.accessLog = accessLog;
		this.clock = clock;
	}

	public SsbtekBasis getBasis(final String municipalityId, final String namespace, final String errandId, final String role, final String childPartyId,
		final LocalDate from, final LocalDate to) {
		validateChildSelection(role, childPartyId);
		errandService.readErrand(municipalityId, namespace, errandId);
		final var partyId = resolvePartyId(municipalityId, namespace, errandId, role, childPartyId);
		final var applicant = personalNumber(municipalityId, partyId);
		final var today = LocalDate.now(clock);
		final var fromDate = resolveFrom(from, to, today);
		final var toDate = endTodayAtTheLatest(resolveTo(from, to, today), today);

		if (fromDate.isAfter(toDate)) {
			throw Problem.valueOf(BAD_REQUEST, "'from' must not be after 'to'");
		}

		final var agencies = basisFor(municipalityId, applicant, fromDate, toDate);
		// Logged before it is returned: a read that cannot be logged is not served.
		accessLog.recordRead(municipalityId, namespace, errandId, ACCESS_TARGET, describeRead(role, childPartyId, fromDate, toDate));

		return SsbtekBasis.create()
			.withFrom(fromDate)
			.withTo(toDate)
			.withAgencies(agencies);
	}

	private static String describeRead(final String role, final String childPartyId, final LocalDate fromDate, final LocalDate toDate) {
		// A child is named by partyId, never by personal number.
		final var person = ofNullable(childPartyId).map(id -> role + " " + id).orElse(role);
		return "Läste SSBTEK för %s, %s till %s".formatted(person, fromDate.format(ISO_LOCAL_DATE), toDate.format(ISO_LOCAL_DATE));
	}

	private static LocalDate resolveFrom(final LocalDate from, final LocalDate to, final LocalDate today) {
		if (from != null) {
			return from;
		}
		final var lastMonth = ofNullable(to).map(YearMonth::from).orElseGet(() -> YearMonth.from(today));
		return lastMonth.minusMonths(RULE_PERIOD_LOOKBACK_MONTHS).atDay(1);
	}

	private static LocalDate resolveTo(final LocalDate from, final LocalDate to, final LocalDate today) {
		if (to != null) {
			return to;
		}
		final var firstMonth = ofNullable(from).map(YearMonth::from).orElseGet(() -> YearMonth.from(today).minusMonths(RULE_PERIOD_LOOKBACK_MONTHS));
		return firstMonth.plusMonths(RULE_PERIOD_LOOKBACK_MONTHS).atEndOfMonth();
	}

	private static LocalDate endTodayAtTheLatest(final LocalDate end, final LocalDate today) {
		if (end.isAfter(today)) {
			return today;
		}
		return end;
	}

	private Map<String, Map<String, Object>> basisFor(final String municipalityId, final String applicant, final LocalDate fromDate, final LocalDate toDate) {
		return SsbtekPaymentViewFields.ALLOWLIST.retainIn(
			financialAidIntegration.getFinancialAidBasis(municipalityId, applicant, fromDate.format(ISO_LOCAL_DATE), toDate.format(ISO_LOCAL_DATE)));
	}

	private static void validateChildSelection(final String role, final String childPartyId) {
		final var isChild = ROLE_CHILD.equals(role);
		if (isChild && childPartyId == null) {
			throw Problem.valueOf(BAD_REQUEST, "'childPartyId' is required when person is CHILD");
		}
		if (!isChild && childPartyId != null) {
			throw Problem.valueOf(BAD_REQUEST, "'childPartyId' is only allowed when person is CHILD");
		}
	}

	private String resolvePartyId(final String municipalityId, final String namespace, final String errandId, final String role, final String childPartyId) {
		if (ROLE_CHILD.equals(role)) {
			return householdChildPartyId(errandId, childPartyId);
		}
		return householdPartyId(municipalityId, namespace, errandId, role);
	}

	private String householdChildPartyId(final String errandId, final String childPartyId) {
		return financialAssistanceRepository.findByErrandId(errandId)
			.map(FinancialAssistanceEntity::getChildren)
			.orElseGet(List::of)
			.stream()
			.map(FaChild::getPartyId)
			.filter(childPartyId::equals)
			.findFirst()
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, "Errand %s has no household child with partyId %s".formatted(errandId, childPartyId)));
	}

	private String householdPartyId(final String municipalityId, final String namespace, final String errandId, final String role) {
		final var persons = financialAssistanceRepository.findByErrandId(errandId)
			.map(FinancialAssistanceEntity::getPersons)
			.orElseGet(List::of);
		return HouseholdPartyService.resolvePartyId(stakeholderService.readAll(municipalityId, namespace, errandId), persons, role)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, "Errand %s has no household member with role %s".formatted(errandId, role)));
	}

	private String personalNumber(final String municipalityId, final String partyId) {
		return citizenService.getPersonalNumber(municipalityId, partyId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, "No citizen found for partyId " + partyId));
	}
}
