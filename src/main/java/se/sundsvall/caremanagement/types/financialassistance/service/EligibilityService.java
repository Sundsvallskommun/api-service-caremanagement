package se.sundsvall.caremanagement.types.financialassistance.service;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.citizen.service.CitizenService;
import se.sundsvall.caremanagement.core.api.model.Errand;
import se.sundsvall.caremanagement.core.spi.ErrandQueryService;
import se.sundsvall.caremanagement.lifecare.service.LifecareCaseService;
import se.sundsvall.caremanagement.lifecare.service.LifecareCaseSummary;
import se.sundsvall.caremanagement.types.financialassistance.api.model.ApplicationSuggestion;
import se.sundsvall.caremanagement.types.financialassistance.api.model.EligibilityRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.EligibilityResponse;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FinancialAssistanceRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaPerson;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FinancialAssistanceEntity;
import se.sundsvall.dept44.problem.ThrowableProblem;

import static java.util.Comparator.comparing;
import static java.util.Comparator.naturalOrder;
import static java.util.Comparator.nullsFirst;
import static java.util.Optional.ofNullable;
import static org.springframework.util.StringUtils.hasText;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.APPLICATION_TYPE_NEW;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.APPLICATION_TYPE_RENEWAL;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.APPLICATION_TYPE_SUPPLEMENTARY;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.ROLE_CO_APPLICANT;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUGS;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUG_NEW;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUG_RENEWAL;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUG_SUPPLEMENTARY;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.TERMINAL_STATUSES;

@Service
@Transactional(readOnly = true)
public class EligibilityService {

	static final String REASON_NO_EXISTING_CASE = "NO_EXISTING_CASE";
	static final String REASON_MARITAL_STATUS_CHANGED = "MARITAL_STATUS_CHANGED";
	static final String REASON_NO_RECENT_DECISION = "NO_RECENT_DECISION";
	static final String REASON_ONGOING_APPLICATION = "ONGOING_APPLICATION";
	static final String REASON_EXISTING_CASE = "EXISTING_CASE";
	static final String REASON_ALL_TYPES_TEST = "ALL_TYPES_TEST";

	static final String INTRO_TEXT_SINGLE = "Utifrån dina uppgifter kan du göra någon av följande ansökningar:";
	static final String INTRO_TEXT_JOINT = "Utifrån era uppgifter kan ni göra någon av följande ansökningar:";
	static final String DESCRIPTION_NEW = "första gången du ansöker eller om det var längesen du ansökte";
	static final String DESCRIPTION_RENEWAL = "du har ansökt tidigare och inte haft ett längre uppehåll";

	private static final String[] MONTHS_SV = {
		"januari", "februari", "mars", "april", "maj", "juni", "juli", "augusti", "september", "oktober", "november", "december"
	};

	private final ErrandQueryService errandQueryService;
	private final FinancialAssistanceRepository financialAssistanceRepository;
	private final LifecareCaseService lifecareCaseService;
	private final CitizenService citizenService;
	private final int windowDays;
	private final boolean requireOpenCase;
	private final boolean returnAllTypes;

	EligibilityService(final ErrandQueryService errandQueryService, final FinancialAssistanceRepository financialAssistanceRepository,
		final LifecareCaseService lifecareCaseService, final CitizenService citizenService,
		@Value("${financial-assistance.eligibility.duplicate-window-days:90}") final int windowDays,
		@Value("${financial-assistance.eligibility.require-open-case:false}") final boolean requireOpenCase,
		@Value("${financial-assistance.eligibility.return-all-types:false}") final boolean returnAllTypes) {
		this.errandQueryService = errandQueryService;
		this.financialAssistanceRepository = financialAssistanceRepository;
		this.lifecareCaseService = lifecareCaseService;
		this.citizenService = citizenService;
		this.windowDays = windowDays;
		this.requireOpenCase = requireOpenCase;
		this.returnAllTypes = returnAllTypes;
	}

	public EligibilityResponse evaluate(final String municipalityId, final String namespace, final EligibilityRequest request) {
		final var today = LocalDate.now(ZoneId.systemDefault());
		final var currentMonth = YearMonth.from(today);
		final var nextMonth = currentMonth.plusMonths(1);
		final var cutoff = OffsetDateTime.now(ZoneId.systemDefault()).minusDays(windowDays);
		final var hasCoApplicant = hasText(request.getCoApplicant());

		// Test override: skips every gate, the protected-identity check included.
		if (returnAllTypes) {
			return allTypesResponse(hasCoApplicant, currentMonth);
		}

		if (anyPartyProtected(municipalityId, request, hasCoApplicant)) {
			return protectedIdentityResponse(hasCoApplicant);
		}

		final var response = EligibilityResponse.create()
			.withWindowDays(windowDays)
			.withHasCoApplicant(hasCoApplicant)
			.withIntroText(introText(hasCoApplicant));

		final var lifecare = loadLifecare(municipalityId, request, today, hasCoApplicant);
		applyLifecareFacts(response, lifecare);

		final var cmRecords = loadCmRecords(municipalityId, namespace, request);
		final var existsInCm = cmRecords.stream().anyMatch(cm -> personIn(cm.fa(), request.getApplicant()));
		response.setExistsInCm(existsInCm);
		response.setExistsInLc(lifecare.applicant().hasFootprint());

		if (!bothPartiesExist(cmRecords, lifecare, request, existsInCm, hasCoApplicant, requireOpenCase)) {
			return newApplication(response, REASON_NO_EXISTING_CASE,
				"Inget befintligt ärende hittades" + lifecareNote(lifecare.checked()) + ". Föreslår en nyansökan.");
		}

		final var previousHadCoApplicant = previousHadCoApplicant(cmRecords, lifecare.applicant());
		final var maritalStatusMatches = hasCoApplicant == previousHadCoApplicant && sameCoApplicantIfKnown(cmRecords, request);
		response.setMaritalStatusMatches(maritalStatusMatches);
		if (!maritalStatusMatches) {
			return newApplication(response, REASON_MARITAL_STATUS_CHANGED,
				"Civilståndet skiljer sig från föregående ansökan. Föreslår en nyansökan.");
		}

		return perMonthResponse(response, cmRecords, lifecare, currentMonth, nextMonth, cutoff);
	}

	private boolean anyPartyProtected(final String municipalityId, final EligibilityRequest request, final boolean hasCoApplicant) {
		return hasProtectedIdentity(municipalityId, request.getApplicant())
			|| (hasCoApplicant && hasProtectedIdentity(municipalityId, request.getCoApplicant()));
	}

	private LifecareFacts loadLifecare(final String municipalityId, final EligibilityRequest request, final LocalDate today, final boolean hasCoApplicant) {
		try {
			final var applicant = lifecareCaseService.summarize(municipalityId, null, request.getApplicant(), today);
			LifecareCaseSummary coApplicant = null;
			if (hasCoApplicant) {
				coApplicant = lifecareCaseService.summarize(municipalityId, null, request.getCoApplicant(), today);
			}
			return new LifecareFacts(true, applicant, coApplicant);
		} catch (final ThrowableProblem e) {
			LifecareCaseSummary coApplicant = null;
			if (hasCoApplicant) {
				coApplicant = LifecareCaseSummary.none();
			}
			return new LifecareFacts(false, LifecareCaseSummary.none(), coApplicant);
		}
	}

	private static void applyLifecareFacts(final EligibilityResponse response, final LifecareFacts lifecare) {
		response.setLifecareChecked(lifecare.checked());
		response.setHasOpenCase(lifecare.applicant().hasOpenCase());
		response.setHasPreviousCalculation(lifecare.applicant().hasCalculation());
		ofNullable(lifecare.applicant().latestDecisionPeriod()).ifPresent(period -> {
			response.setLatestDecisionPeriodMonth(period.getMonthValue());
			response.setLatestDecisionPeriodYear(period.getYear());
		});
	}

	private static boolean bothPartiesExist(final List<CmRecord> cmRecords, final LifecareFacts lifecare, final EligibilityRequest request,
		final boolean existsInCm, final boolean hasCoApplicant, final boolean requireOpenCase) {
		final var applicantExists = existsInCm || existsInLifecare(lifecare.applicant(), requireOpenCase);
		final var coApplicantExists = !hasCoApplicant
			|| cmRecords.stream().anyMatch(cm -> personIn(cm.fa(), request.getCoApplicant()))
			|| ((lifecare.coApplicant() != null) && existsInLifecare(lifecare.coApplicant(), requireOpenCase));
		return applicantExists && coApplicantExists;
	}

	private static boolean existsInLifecare(final LifecareCaseSummary summary, final boolean requireOpenCase) {
		if (!requireOpenCase) {
			return summary.hasFootprint();
		}
		// An unknown status falls back to the footprint, so an unrecognised FamilyCare status never locks anyone out.
		return ofNullable(summary.hasOpenCase()).orElseGet(summary::hasFootprint);
	}

	private static String introText(final boolean hasCoApplicant) {
		if (hasCoApplicant) {
			return INTRO_TEXT_JOINT;
		}
		return INTRO_TEXT_SINGLE;
	}

	private static String lifecareNote(final boolean lifecareChecked) {
		if (lifecareChecked) {
			return "";
		}
		return " (Lifecare kunde inte nås)";
	}

	private static EligibilityResponse perMonthResponse(final EligibilityResponse response, final List<CmRecord> cmRecords,
		final LifecareFacts lifecare, final YearMonth currentMonth, final YearMonth nextMonth, final OffsetDateTime cutoff) {

		final var applicantLc = lifecare.applicant();
		final var existsThisMonth = applicationExists(cmRecords, applicantLc, currentMonth, cutoff);
		final var existsNextMonth = applicationExists(cmRecords, applicantLc, nextMonth, cutoff);
		final var currentMonthDecided = applicantLc.decisionMonths().contains(currentMonth);
		final var previousMonthDecided = applicantLc.decisionMonths().contains(currentMonth.minusMonths(1));
		final var monthBeforePreviousDecided = applicantLc.decisionMonths().contains(currentMonth.minusMonths(2));

		response.setApplicationExistsThisMonth(existsThisMonth);
		response.setApplicationExistsNextMonth(existsNextMonth);
		response.setCurrentMonthDecided(currentMonthDecided);
		response.setPreviousMonthDecided(previousMonthDecided);
		response.setMonthBeforePreviousDecided(monthBeforePreviousDecided);

		final var thisMonth = monthSuggestion(currentMonth, existsThisMonth, !currentMonthDecided);
		final var nextMonthSuggestion = monthSuggestion(nextMonth, existsNextMonth, currentMonthDecided);

		if (currentMonthDecided) {
			return existingCase(response, List.of(nextMonthSuggestion, thisMonth),
				"Beslut finns för aktuell månad. Föreslår en återansökan för nästa månad eller en tilläggsansökan.");
		}

		if (previousMonthDecided || monthBeforePreviousDecided) {
			return existingCase(response, List.of(thisMonth, nextMonthSuggestion),
				"Senaste beslutet avser en tidigare månad. Föreslår en återansökan för innevarande eller nästa månad.");
		}

		// With Lifecare unreachable the decision history is unknown, so an existing applicant keeps the renewal.
		if (!lifecare.checked()) {
			return existingCase(response, List.of(thisMonth, nextMonthSuggestion),
				"Befintligt ärende utan beslut för aktuell månad (Lifecare kunde inte nås). Föreslår en återansökan för aktuell månad.");
		}

		return noRecentDecisionResponse(response, existsThisMonth, existsNextMonth, currentMonth, nextMonth);
	}

	private static EligibilityResponse existingCase(final EligibilityResponse response,
		final List<ApplicationSuggestion> suggestions, final String message) {
		response.setSuggestions(suggestions);
		response.setReasonCode(REASON_EXISTING_CASE);
		response.setMessage(message);
		return response;
	}

	private static EligibilityResponse noRecentDecisionResponse(final EligibilityResponse response, final boolean existsThisMonth,
		final boolean existsNextMonth, final YearMonth currentMonth, final YearMonth nextMonth) {

		if (!existsThisMonth && !existsNextMonth) {
			response.setSuggestions(List.of(suggestion(SLUG_NEW, null, true)));
			response.setReasonCode(REASON_NO_RECENT_DECISION);
			response.setMessage("Inget beslut finns för de två senaste månaderna. Föreslår en nyansökan.");
			return response;
		}

		final var suggestions = new ArrayList<ApplicationSuggestion>();
		if (existsThisMonth) {
			suggestions.add(suggestion(SLUG_SUPPLEMENTARY, currentMonth, true));
		}
		if (existsNextMonth) {
			suggestions.add(suggestion(SLUG_SUPPLEMENTARY, nextMonth, suggestions.isEmpty()));
		}
		response.setSuggestions(List.copyOf(suggestions));
		response.setReasonCode(REASON_ONGOING_APPLICATION);
		response.setMessage("Det finns redan en pågående ansökan för perioden. Föreslår en tilläggsansökan.");
		return response;
	}

	private record LifecareFacts(boolean checked, LifecareCaseSummary applicant, LifecareCaseSummary coApplicant) {
	}

	private static EligibilityResponse allTypesResponse(final boolean hasCoApplicant, final YearMonth currentMonth) {
		return EligibilityResponse.create()
			.withHasCoApplicant(hasCoApplicant)
			.withIntroText(introText(hasCoApplicant))
			.withReasonCode(REASON_ALL_TYPES_TEST)
			.withMessage("Testläge: alla ansökningstyper returneras (gemensam-ingång-routningen kringgås).")
			.withSuggestions(List.of(
				suggestion(SLUG_NEW, null, true),
				suggestion(SLUG_RENEWAL, currentMonth, false),
				suggestion(SLUG_SUPPLEMENTARY, currentMonth, false)));
	}

	// A lookup answering with a problem counts as not protected, so an outage degrades to normal routing. Safe only
	// because the created errand is checked again, failing closed, before any automatic preparation.
	private boolean hasProtectedIdentity(final String municipalityId, final String partyId) {
		return citizenProtected(municipalityId, partyId) || lifecareProtected(municipalityId, partyId);
	}

	private boolean citizenProtected(final String municipalityId, final String partyId) {
		try {
			return citizenService.hasProtectedIdentity(municipalityId, partyId);
		} catch (final ThrowableProblem e) {
			return false;
		}
	}

	private boolean lifecareProtected(final String municipalityId, final String partyId) {
		try {
			return lifecareCaseService.hasProtectedIdentity(municipalityId, null, partyId);
		} catch (final ThrowableProblem e) {
			return false;
		}
	}

	// No reason, message or flag: the protected status must not leak across the API.
	private static EligibilityResponse protectedIdentityResponse(final boolean hasCoApplicant) {
		return EligibilityResponse.create()
			.withHasCoApplicant(hasCoApplicant)
			.withSuggestions(List.of());
	}

	private static EligibilityResponse newApplication(final EligibilityResponse response, final String reasonCode, final String message) {
		response.setSuggestions(List.of(suggestion(SLUG_NEW, null, true)));
		response.setReasonCode(reasonCode);
		response.setMessage(message);
		return response;
	}

	private static ApplicationSuggestion monthSuggestion(final YearMonth month, final boolean exists, final boolean recommended) {
		final String slug;
		if (exists) {
			slug = SLUG_SUPPLEMENTARY;
		} else {
			slug = SLUG_RENEWAL;
		}
		return suggestion(slug, month, recommended);
	}

	private static boolean applicationExists(final List<CmRecord> cmRecords, final LifecareCaseSummary applicantLc,
		final YearMonth month, final OffsetDateTime cutoff) {
		return ongoingInCm(cmRecords, month, cutoff) || applicantLc.decisionMonths().contains(month);
	}

	private static boolean ongoingInCm(final List<CmRecord> cmRecords, final YearMonth month, final OffsetDateTime cutoff) {
		return cmRecords.stream()
			.anyMatch(cm -> periodEquals(cm.fa(), month) && isOngoing(cm.errand()) && createdWithin(cm.errand(), cutoff));
	}

	private static boolean isOngoing(final Errand errand) {
		return ofNullable(errand.getStatus()).map(status -> !TERMINAL_STATUSES.contains(status)).orElse(true);
	}

	private static boolean previousHadCoApplicant(final List<CmRecord> cmRecords, final LifecareCaseSummary applicantLc) {
		return cmRecords.stream().findFirst()
			.map(cm -> hasCoApplicantPerson(cm.fa()))
			.orElseGet(applicantLc::hasCoApplicant);
	}

	private static boolean sameCoApplicantIfKnown(final List<CmRecord> cmRecords, final EligibilityRequest request) {
		if (!hasText(request.getCoApplicant())) {
			return true;
		}
		return cmRecords.stream().findFirst()
			.flatMap(cm -> coApplicantPartyId(cm.fa()))
			.map(previous -> previous.equals(request.getCoApplicant()))
			.orElse(true);
	}

	private static Optional<String> coApplicantPartyId(final FinancialAssistanceEntity fa) {
		return ofNullable(fa.getPersons()).orElseGet(List::of).stream()
			.filter(person -> ROLE_CO_APPLICANT.equals(person.getRole()))
			.map(FaPerson::getPartyId)
			.filter(StringUtils::hasText)
			.findFirst();
	}

	private List<CmRecord> loadCmRecords(final String municipalityId, final String namespace, final EligibilityRequest request) {
		final var ids = new LinkedHashSet<>(financialAssistanceRepository.findErrandIdsByPartyId(request.getApplicant()));
		if (hasText(request.getCoApplicant())) {
			ids.addAll(financialAssistanceRepository.findErrandIdsByPartyId(request.getCoApplicant()));
		}
		return ids.stream()
			.map(id -> errandQueryService.findErrand(municipalityId, namespace, id))
			.flatMap(Optional::stream)
			.filter(errand -> errand.getTypeSlug() != null && SLUGS.contains(errand.getTypeSlug()))
			.map(errand -> new CmRecord(errand, financialAssistanceRepository.findByErrandId(errand.getId()).orElse(null)))
			.filter(cm -> cm.fa() != null)
			.sorted(comparing((CmRecord cm) -> cm.errand().getCreated(), nullsFirst(naturalOrder())).reversed())
			.toList();
	}

	private static boolean personIn(final FinancialAssistanceEntity fa, final String partyId) {
		return ofNullable(fa.getPersons()).orElseGet(List::of).stream()
			.anyMatch(person -> partyId.equals(person.getPartyId()));
	}

	private static boolean hasCoApplicantPerson(final FinancialAssistanceEntity fa) {
		return ofNullable(fa.getPersons()).orElseGet(List::of).stream()
			.anyMatch(person -> ROLE_CO_APPLICANT.equals(person.getRole()) && hasText(person.getPartyId()));
	}

	private static boolean periodEquals(final FinancialAssistanceEntity fa, final YearMonth month) {
		return ofNullable(fa.getPeriodMonth()).map(m -> m == month.getMonthValue()).orElse(false)
			&& ofNullable(fa.getPeriodYear()).map(y -> y == month.getYear()).orElse(false);
	}

	private static boolean createdWithin(final Errand errand, final OffsetDateTime cutoff) {
		return errand.getCreated() != null && !errand.getCreated().isBefore(cutoff);
	}

	private static ApplicationSuggestion suggestion(final String slug, final YearMonth period, final boolean recommended) {
		return ApplicationSuggestion.create()
			.withTypeSlug(slug)
			.withApplicationType(applicationTypeFor(slug))
			.withPeriodMonth(ofNullable(period).map(YearMonth::getMonthValue).orElse(null))
			.withPeriodYear(ofNullable(period).map(YearMonth::getYear).orElse(null))
			.withRecommended(recommended)
			.withLabel(label(slug, period))
			.withDescription(description(slug));
	}

	private static String description(final String slug) {
		return switch (slug) {
			case SLUG_NEW -> DESCRIPTION_NEW;
			case SLUG_RENEWAL -> DESCRIPTION_RENEWAL;
			default -> null;
		};
	}

	private static String applicationTypeFor(final String slug) {
		return switch (slug) {
			case SLUG_NEW -> APPLICATION_TYPE_NEW;
			case SLUG_RENEWAL -> APPLICATION_TYPE_RENEWAL;
			default -> APPLICATION_TYPE_SUPPLEMENTARY;
		};
	}

	private static String label(final String slug, final YearMonth period) {
		final var base = switch (slug) {
			case SLUG_NEW -> "Nyansökan";
			case SLUG_RENEWAL -> "Återansökan";
			default -> "Tilläggsansökan";
		};
		if (period == null) {
			return base;
		}
		return base + " för " + MONTHS_SV[period.getMonthValue() - 1] + " " + period.getYear();
	}

	private record CmRecord(Errand errand, FinancialAssistanceEntity fa) {
	}
}
