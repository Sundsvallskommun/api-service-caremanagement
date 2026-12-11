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

/**
 * An errand's household member's SSBTEK basis, read live through api-service-financial-aid so a caseworker can see what
 * the agencies answered. The person is the errand's applicant, co-applicant or a household child named on the
 * application, resolved from the errand and never taken from the caller. Their personnummer comes from Citizen.
 *
 * <p>
 * Each served read is logged on the errand with the person and the period, and a read that cannot be logged is not
 * served. Only the fields in {@link SsbtekPaymentViewFields} are returned; the personnummer, names and addresses in the
 * agencies' answers are dropped. Nothing is stored.
 * </p>
 */
@Service
@Transactional(readOnly = true)
public class FinancialAssistanceSsbtekService {

	/**
	 * How many months the default window reaches back: the SSBTEK rule periods are M−2 (jämförelseperiod), M−1
	 * (kontrollperiod) and M (ansökningsperiod).
	 */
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

	/**
	 * Reads the SSBTEK basis of an errand's applicant, co-applicant or household child for a period, and logs the read on
	 * the errand before it is returned. A missing bound is filled in whole months from the other one, or from the
	 * current month when both are missing: M−2 through M. An end after today is read up to today, since SSBTEK has no
	 * future payments. Both bounds are echoed on the response.
	 *
	 * @param  municipalityId the id of the municipality
	 * @param  namespace      the errand's namespace
	 * @param  errandId       the errand whose household member is read
	 * @param  role           {@code APPLICANT}, {@code CO_APPLICANT} or {@code CHILD}
	 * @param  childPartyId   the household child to read when {@code role} is {@code CHILD}, otherwise {@code null}
	 * @param  from           inclusive start of the period, or {@code null} to derive it
	 * @param  to             inclusive end of the period, or {@code null} to derive it
	 * @return                the payment fields of the per-agency basis plus the resolved period
	 */
	public SsbtekBasis getBasis(final String municipalityId, final String namespace, final String errandId, final String role, final String childPartyId,
		final LocalDate from, final LocalDate to) {
		validateChildSelection(role, childPartyId);
		errandService.readErrand(municipalityId, namespace, errandId); // scope check (404 when missing)
		final var partyId = resolvePartyId(municipalityId, namespace, errandId, role, childPartyId);
		final var applicant = personalNumber(municipalityId, partyId);
		final var today = LocalDate.now(clock);
		final var fromDate = resolveFrom(from, to, today);
		final var toDate = endTodayAtTheLatest(resolveTo(from, to, today), today);

		if (fromDate.isAfter(toDate)) {
			throw Problem.valueOf(BAD_REQUEST, "'from' must not be after 'to'");
		}

		final var agencies = basisFor(municipalityId, applicant, fromDate, toDate);
		accessLog.recordRead(municipalityId, namespace, errandId, ACCESS_TARGET, describeRead(role, childPartyId, fromDate, toDate));

		return SsbtekBasis.create()
			.withFrom(fromDate)
			.withTo(toDate)
			.withAgencies(agencies);
	}

	/** Whose basis and which period, for the access log. A child is named by partyId, never by personnummer. */
	private static String describeRead(final String role, final String childPartyId, final LocalDate fromDate, final LocalDate toDate) {
		final var person = ofNullable(childPartyId).map(id -> role + " " + id).orElse(role);
		return "Läste SSBTEK för %s, %s till %s".formatted(person, fromDate.format(ISO_LOCAL_DATE), toDate.format(ISO_LOCAL_DATE));
	}

	/** The explicit start, else the first day of the month {@value #RULE_PERIOD_LOOKBACK_MONTHS} back from the end. */
	private static LocalDate resolveFrom(final LocalDate from, final LocalDate to, final LocalDate today) {
		if (from != null) {
			return from;
		}
		final var lastMonth = ofNullable(to).map(YearMonth::from).orElseGet(() -> YearMonth.from(today));
		return lastMonth.minusMonths(RULE_PERIOD_LOOKBACK_MONTHS).atDay(1);
	}

	/** The explicit end, else the last day of the month {@value #RULE_PERIOD_LOOKBACK_MONTHS} on from the start. */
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

	/**
	 * The agencies' answers reduced to the payment view's fields. Never returns {@code null} — an agency-less answer is
	 * rendered as an empty map so the frontend has one shape.
	 */
	private Map<String, Map<String, Object>> basisFor(final String municipalityId, final String applicant, final LocalDate fromDate, final LocalDate toDate) {
		return SsbtekPaymentViewFields.ALLOWLIST.retainIn(
			financialAidIntegration.getFinancialAidBasis(municipalityId, applicant, fromDate.format(ISO_LOCAL_DATE), toDate.format(ISO_LOCAL_DATE)));
	}

	/** A child is named by partyId and only a child is: the pairing is checked before anything is read. */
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

	/** The child's partyId when the errand's application names that child, or 404 — never a caller-chosen person. */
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

	/** The partyId of the errand's member in {@code role}, or 404 when the household has none. */
	private String householdPartyId(final String municipalityId, final String namespace, final String errandId, final String role) {
		final var persons = financialAssistanceRepository.findByErrandId(errandId)
			.map(FinancialAssistanceEntity::getPersons)
			.orElseGet(List::of);
		return HouseholdPartyService.resolvePartyId(stakeholderService.readAll(municipalityId, namespace, errandId), persons, role)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, "Errand %s has no household member with role %s".formatted(errandId, role)));
	}

	/** Resolve a partyId to the personnummer SSBTEK needs, or 404 when the citizen is unknown. */
	private String personalNumber(final String municipalityId, final String partyId) {
		return citizenService.getPersonalNumber(municipalityId, partyId)
			.orElseThrow(() -> Problem.valueOf(NOT_FOUND, "No citizen found for partyId " + partyId));
	}
}
