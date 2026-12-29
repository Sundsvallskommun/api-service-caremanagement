package se.sundsvall.caremanagement.types.financialassistance.configuration;

import java.util.Map;
import java.util.Set;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import se.sundsvall.caremanagement.core.service.registry.ErrandTypeContribution;
import se.sundsvall.caremanagement.errandtypes.service.ErrandTypeSchemaContribution;
import se.sundsvall.caremanagement.stakeholders.api.model.RoleDefinition;
import se.sundsvall.caremanagement.stakeholders.service.StakeholderRoleContribution;

@Configuration
public class FinancialAssistanceModuleConfig {

	public static final String SLUG_NEW = "financial-assistance-new";
	public static final String SLUG_RENEWAL = "financial-assistance-renewal";
	public static final String SLUG_SUPPLEMENTARY = "financial-assistance-supplementary";

	public static final String APPLICATION_TYPE_NEW = "NEW";
	public static final String APPLICATION_TYPE_RENEWAL = "RENEWAL";
	public static final String APPLICATION_TYPE_SUPPLEMENTARY = "SUPPLEMENTARY";

	public static final Map<String, String> SLUG_TO_APPLICATION_TYPE = Map.of(
		SLUG_NEW, APPLICATION_TYPE_NEW,
		SLUG_RENEWAL, APPLICATION_TYPE_RENEWAL,
		SLUG_SUPPLEMENTARY, APPLICATION_TYPE_SUPPLEMENTARY);

	public static final Set<String> SLUGS = Set.copyOf(SLUG_TO_APPLICATION_TYPE.keySet());

	private static final String DISPLAY_NEW = "Nyansökan";
	private static final String DISPLAY_RENEWAL = "Återansökan";
	private static final String DISPLAY_SUPPLEMENTARY = "Tilläggsansökan";

	public static final String STATUS_RECEIVED = "RECEIVED";
	public static final String STATUS_NEEDS_MANUAL_REVIEW = "NEEDS_MANUAL_REVIEW";
	public static final String STATUS_UNDER_REVIEW = "UNDER_REVIEW";
	public static final String STATUS_AWAITING_DECISION = "AWAITING_DECISION";
	public static final String STATUS_SUPPLEMENT_REQUESTED = "SUPPLEMENT_REQUESTED";
	public static final String STATUS_GRANTED = "GRANTED";
	public static final String STATUS_REJECTED = "REJECTED";
	public static final String STATUS_PAID = "PAID";
	public static final String STATUS_CLOSED = "CLOSED";
	public static final String STATUS_WITHDRAWN = "WITHDRAWN";

	public static final Set<String> TERMINAL_STATUSES = Set.of(STATUS_CLOSED, STATUS_WITHDRAWN, STATUS_REJECTED);

	public static final String OUTCOME_BIFALL = "BIFALL";
	public static final String OUTCOME_DELAVSLAG = "DELAVSLAG";
	public static final String OUTCOME_AVSLAG = "AVSLAG";

	public static final Set<String> OUTCOMES = Set.of(OUTCOME_BIFALL, OUTCOME_DELAVSLAG, OUTCOME_AVSLAG);

	public static final Set<String> OUTCOMES_CARRYING_AMOUNT = Set.of(OUTCOME_BIFALL, OUTCOME_DELAVSLAG);

	public static boolean outcomeCarriesAmount(final String outcome) {
		return outcome != null && OUTCOMES_CARRYING_AMOUNT.contains(outcome);
	}

	private static final String DISPLAY_RECEIVED = "Inkommen";
	private static final String DISPLAY_NEEDS_MANUAL_REVIEW = "Kräver manuell granskning";
	private static final String DISPLAY_UNDER_REVIEW = "Under utredning";
	private static final String DISPLAY_SUPPLEMENT_REQUESTED = "Komplettering begärd";
	private static final String DISPLAY_AWAITING_DECISION = "Väntar på beslut";
	private static final String DISPLAY_GRANTED = "Beviljad";
	private static final String DISPLAY_REJECTED = "Avslagen";
	private static final String DISPLAY_PAID = "Utbetald";
	private static final String DISPLAY_WITHDRAWN = "Återtagen";
	private static final String DISPLAY_CLOSED = "Avslutad";

	public static final String ROLE_APPLICANT = "APPLICANT";
	public static final String ROLE_CO_APPLICANT = "CO_APPLICANT";

	public static String applicationTypeForSlug(final String slug) {
		return SLUG_TO_APPLICATION_TYPE.get(slug);
	}

	@Bean
	ErrandTypeContribution financialAssistanceNewType() {
		return typeContribution(SLUG_NEW, DISPLAY_NEW);
	}

	@Bean
	ErrandTypeContribution financialAssistanceRenewalType() {
		return typeContribution(SLUG_RENEWAL, DISPLAY_RENEWAL);
	}

	@Bean
	ErrandTypeContribution financialAssistanceSupplementaryType() {
		return typeContribution(SLUG_SUPPLEMENTARY, DISPLAY_SUPPLEMENTARY);
	}

	@Bean
	StakeholderRoleContribution financialAssistanceNewRoles() {
		return roleContribution(SLUG_NEW);
	}

	@Bean
	StakeholderRoleContribution financialAssistanceRenewalRoles() {
		return roleContribution(SLUG_RENEWAL);
	}

	@Bean
	StakeholderRoleContribution financialAssistanceSupplementaryRoles() {
		return roleContribution(SLUG_SUPPLEMENTARY);
	}

	@Bean
	ErrandTypeSchemaContribution financialAssistanceNewSchema() {
		return FinancialAssistanceSchema.contribution(SLUG_NEW, APPLICATION_TYPE_NEW);
	}

	@Bean
	ErrandTypeSchemaContribution financialAssistanceRenewalSchema() {
		return FinancialAssistanceSchema.contribution(SLUG_RENEWAL, APPLICATION_TYPE_RENEWAL);
	}

	@Bean
	ErrandTypeSchemaContribution financialAssistanceSupplementarySchema() {
		return FinancialAssistanceSchema.contribution(SLUG_SUPPLEMENTARY, APPLICATION_TYPE_SUPPLEMENTARY);
	}

	private static ErrandTypeContribution typeContribution(final String slug, final String displayName) {
		return ErrandTypeContribution.builder(slug)
			.displayName(displayName)
			.typedCreateOnly(true)
			.status(STATUS_RECEIVED, DISPLAY_RECEIVED)
			.status(STATUS_NEEDS_MANUAL_REVIEW, DISPLAY_NEEDS_MANUAL_REVIEW)
			.status(STATUS_UNDER_REVIEW, DISPLAY_UNDER_REVIEW)
			.status(STATUS_SUPPLEMENT_REQUESTED, DISPLAY_SUPPLEMENT_REQUESTED)
			.status(STATUS_AWAITING_DECISION, DISPLAY_AWAITING_DECISION)
			.status(STATUS_GRANTED, DISPLAY_GRANTED)
			.status(STATUS_REJECTED, DISPLAY_REJECTED)
			.status(STATUS_PAID, DISPLAY_PAID)
			.status(STATUS_WITHDRAWN, DISPLAY_WITHDRAWN)
			.status(STATUS_CLOSED, DISPLAY_CLOSED)
			.allowedTransition(STATUS_RECEIVED, STATUS_NEEDS_MANUAL_REVIEW, STATUS_UNDER_REVIEW, STATUS_WITHDRAWN)
			.allowedTransition(STATUS_NEEDS_MANUAL_REVIEW, STATUS_UNDER_REVIEW, STATUS_WITHDRAWN)
			.allowedTransition(STATUS_UNDER_REVIEW, STATUS_AWAITING_DECISION, STATUS_SUPPLEMENT_REQUESTED, STATUS_WITHDRAWN)
			.allowedTransition(STATUS_SUPPLEMENT_REQUESTED, STATUS_UNDER_REVIEW, STATUS_AWAITING_DECISION, STATUS_GRANTED, STATUS_REJECTED, STATUS_WITHDRAWN)
			.allowedTransition(STATUS_AWAITING_DECISION, STATUS_GRANTED, STATUS_REJECTED, STATUS_SUPPLEMENT_REQUESTED, STATUS_WITHDRAWN)
			.allowedTransition(STATUS_GRANTED, STATUS_PAID, STATUS_WITHDRAWN)
			.allowedTransition(STATUS_PAID, STATUS_CLOSED)
			.allowedTransition(STATUS_REJECTED, STATUS_CLOSED)
			.allowedTransition(STATUS_WITHDRAWN, STATUS_CLOSED)
			.build();
	}

	private static StakeholderRoleContribution roleContribution(final String slug) {
		return new StakeholderRoleContribution(slug, Set.of(
			new RoleDefinition(ROLE_APPLICANT, "Applicant", 1, true),
			new RoleDefinition(ROLE_CO_APPLICANT, "Co-applicant", 1, false)));
	}
}
