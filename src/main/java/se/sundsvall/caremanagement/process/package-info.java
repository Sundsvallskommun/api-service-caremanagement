/**
 * Hands errand events to pw-drakel through a transactional outbox and takes the process reports it sends back. A
 * shared module, so type modules can publish process events without declaring the dependency.
 */
@ApplicationModule(displayName = "Process")
package se.sundsvall.caremanagement.process;

import org.springframework.modulith.ApplicationModule;
