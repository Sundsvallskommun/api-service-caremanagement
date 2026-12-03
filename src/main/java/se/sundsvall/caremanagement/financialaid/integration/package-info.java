/**
 * Financial-aid (SSBTEK proxy) integration.
 *
 * <p>
 * Exposes {@link se.sundsvall.caremanagement.financialaid.integration.FinancialAidIntegration} so the financial
 * assistance SSBTEK read can fetch a person's per-agency basis without reaching into the OAuth2/Feign configuration.
 * The basis is an untyped map per agency, so no financial-aid type crosses the module boundary.
 * </p>
 */
@NamedInterface("integration")
package se.sundsvall.caremanagement.financialaid.integration;

import org.springframework.modulith.NamedInterface;
