/**
 * Process module. Hands errand events to pw-drakel through a transactional outbox, takes the process reports pw-drakel
 * sends back, and lets clients signal a running process.
 *
 * Declared as a Modulith shared module (see {@link se.sundsvall.caremanagement.Application}) so the type modules can
 * publish process events without listing it in {@code allowedDependencies}.
 */
@ApplicationModule(displayName = "Process")
package se.sundsvall.caremanagement.process;

import org.springframework.modulith.ApplicationModule;
