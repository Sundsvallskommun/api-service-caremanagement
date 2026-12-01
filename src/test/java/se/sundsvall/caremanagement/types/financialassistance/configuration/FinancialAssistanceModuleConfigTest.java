package se.sundsvall.caremanagement.types.financialassistance.configuration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import se.sundsvall.caremanagement.core.service.registry.ErrandTypeContribution;
import se.sundsvall.caremanagement.stakeholders.api.model.RoleDefinition;
import se.sundsvall.caremanagement.stakeholders.service.StakeholderRoleContribution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUG_NEW;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUG_RENEWAL;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUG_SUPPLEMENTARY;

class FinancialAssistanceModuleConfigTest {

	private final FinancialAssistanceModuleConfig config = new FinancialAssistanceModuleConfig();

	@Test
	void registersThreeTypesWithSharedLifecycle() {
		assertType(config.financialAssistanceNewType(), SLUG_NEW, "Nyansökan");
		assertType(config.financialAssistanceRenewalType(), SLUG_RENEWAL, "Återansökan");
		assertType(config.financialAssistanceSupplementaryType(), SLUG_SUPPLEMENTARY, "Tilläggsansökan");
	}

	private static void assertType(final ErrandTypeContribution contribution, final String slug, final String displayName) {
		assertThat(contribution.typeSlug()).isEqualTo(slug);
		assertThat(contribution.displayName()).isEqualTo(displayName);
		assertThat(contribution.allowedStatuses()).containsExactlyInAnyOrder(
			"RECEIVED", "NEEDS_MANUAL_REVIEW", "UNDER_REVIEW", "AWAITING_DECISION", "SUPPLEMENT_REQUESTED", "GRANTED",
			"REJECTED", "PAID", "CLOSED", "WITHDRAWN");
		assertThat(contribution.statusDisplayNames())
			.containsExactly(
				entry("RECEIVED", "Inkommen"),
				entry("NEEDS_MANUAL_REVIEW", "Kräver manuell granskning"),
				entry("UNDER_REVIEW", "Under utredning"),
				entry("SUPPLEMENT_REQUESTED", "Komplettering begärd"),
				entry("AWAITING_DECISION", "Väntar på beslut"),
				entry("GRANTED", "Beviljad"),
				entry("REJECTED", "Avslagen"),
				entry("PAID", "Utbetald"),
				entry("WITHDRAWN", "Återtagen"),
				entry("CLOSED", "Avslutad"));
		assertThat(contribution.isValidStatus("RECEIVED")).isTrue();
		assertThat(contribution.isValidStatus("NEEDS_MANUAL_REVIEW")).isTrue();
		assertThat(contribution.isValidStatus("BOGUS")).isFalse();
		assertThat(contribution.isValidTransition("RECEIVED", "UNDER_REVIEW")).isTrue();
		assertThat(contribution.isValidTransition("RECEIVED", "NEEDS_MANUAL_REVIEW")).isTrue();
		assertThat(contribution.isValidTransition("NEEDS_MANUAL_REVIEW", "UNDER_REVIEW")).isTrue();
		assertThat(contribution.isValidTransition("GRANTED", "PAID")).isTrue();
		assertThat(contribution.isValidTransition("RECEIVED", "PAID")).isFalse();
	}

	/**
	 * Every status change the end-to-end run with pw-drakel saw, and the ones careM makes itself: at intake, at release and
	 * in the prepare run. Each must stay allowed, or the process or careM gets a 409.
	 */
	@ParameterizedTest
	@CsvSource({
		"RECEIVED, UNDER_REVIEW", "UNDER_REVIEW, AWAITING_DECISION", "AWAITING_DECISION, GRANTED", "AWAITING_DECISION, REJECTED",
		"GRANTED, PAID", "PAID, CLOSED", "REJECTED, CLOSED", "RECEIVED, WITHDRAWN", "UNDER_REVIEW, WITHDRAWN",
		"AWAITING_DECISION, WITHDRAWN", "GRANTED, WITHDRAWN", "RECEIVED, NEEDS_MANUAL_REVIEW", "NEEDS_MANUAL_REVIEW, UNDER_REVIEW",
		"NEEDS_MANUAL_REVIEW, WITHDRAWN", "UNDER_REVIEW, SUPPLEMENT_REQUESTED", "SUPPLEMENT_REQUESTED, AWAITING_DECISION",
		"AWAITING_DECISION, SUPPLEMENT_REQUESTED", "SUPPLEMENT_REQUESTED, UNDER_REVIEW", "SUPPLEMENT_REQUESTED, GRANTED",
		"SUPPLEMENT_REQUESTED, REJECTED", "SUPPLEMENT_REQUESTED, WITHDRAWN", "WITHDRAWN, CLOSED"
	})
	void allowsEveryStatusChangeTheProcessAndCareMMake(final String from, final String to) {
		assertThat(config.financialAssistanceNewType().isValidTransition(from, to)).isTrue();
		assertThat(config.financialAssistanceRenewalType().isValidTransition(from, to)).isTrue();
		assertThat(config.financialAssistanceSupplementaryType().isValidTransition(from, to)).isTrue();
	}

	@ParameterizedTest
	@CsvSource({
		"PAID, WITHDRAWN", "REJECTED, WITHDRAWN", "CLOSED, WITHDRAWN", "WITHDRAWN, UNDER_REVIEW", "CLOSED, RECEIVED", "GRANTED, AWAITING_DECISION"
	})
	void refusesAStatusChangeOutOfTheLifecycle(final String from, final String to) {
		assertThat(config.financialAssistanceRenewalType().isValidTransition(from, to)).isFalse();
	}

	@Test
	void registersApplicantRolesForEverySlug() {
		assertRoles(config.financialAssistanceNewRoles(), SLUG_NEW);
		assertRoles(config.financialAssistanceRenewalRoles(), SLUG_RENEWAL);
		assertRoles(config.financialAssistanceSupplementaryRoles(), SLUG_SUPPLEMENTARY);
	}

	private static void assertRoles(final StakeholderRoleContribution contribution, final String slug) {
		assertThat(contribution.typeSlug()).isEqualTo(slug);
		assertThat(contribution.roles())
			.hasSize(2)
			.extracting(RoleDefinition::code)
			.containsExactlyInAnyOrder("APPLICANT", "CO_APPLICANT");
	}

	@Test
	void mapsEachSlugToItsApplicationType() {
		assertThat(FinancialAssistanceModuleConfig.applicationTypeForSlug(SLUG_NEW)).isEqualTo("NEW");
		assertThat(FinancialAssistanceModuleConfig.applicationTypeForSlug(SLUG_RENEWAL)).isEqualTo("RENEWAL");
		assertThat(FinancialAssistanceModuleConfig.applicationTypeForSlug(SLUG_SUPPLEMENTARY)).isEqualTo("SUPPLEMENTARY");
	}

	@Test
	void onlyGrantingOutcomesCarryAnAmount() {
		assertThat(FinancialAssistanceModuleConfig.outcomeCarriesAmount("BIFALL")).isTrue();
		assertThat(FinancialAssistanceModuleConfig.outcomeCarriesAmount("DELAVSLAG")).isTrue();
		assertThat(FinancialAssistanceModuleConfig.outcomeCarriesAmount("AVSLAG")).isFalse();
		assertThat(FinancialAssistanceModuleConfig.outcomeCarriesAmount("AVVISNING")).isFalse(); // dropped outcome — still no amount
		assertThat(FinancialAssistanceModuleConfig.outcomeCarriesAmount(null)).isFalse();
		assertThat(FinancialAssistanceModuleConfig.outcomeCarriesAmount("bifall")).isFalse();
	}
}
