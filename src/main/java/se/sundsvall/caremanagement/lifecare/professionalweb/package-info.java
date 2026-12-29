/**
 * What careM puts in the Lifecare decision calls, configured under {@code integration.lifecare-professionalweb}.
 *
 * <p>
 * Exposed to the type modules through
 * {@link se.sundsvall.caremanagement.lifecare.professionalweb.ProfessionalWebProperties}. The calls themselves go
 * through {@link se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration}.
 * </p>
 */
@NamedInterface("professionalweb")
package se.sundsvall.caremanagement.lifecare.professionalweb;

import org.springframework.modulith.NamedInterface;
