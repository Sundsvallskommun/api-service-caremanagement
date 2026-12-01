/**
 * Operaton integration module. Evaluates the deployed DMN decisions that hold the modeler-editable rules, through
 * {@link se.sundsvall.caremanagement.operaton.service.ProcessService#evaluateDecision}. Processes run in pw-drakel,
 * not here.
 *
 * Declared as a Modulith shared module (via {@code @Modulithic(sharedModules = "operaton")} on
 * {@link se.sundsvall.caremanagement.Application}) so any module can depend on {@code ProcessService}
 * without listing it in {@code allowedDependencies}.
 */
@ApplicationModule(displayName = "Operaton")
package se.sundsvall.caremanagement.operaton;

import org.springframework.modulith.ApplicationModule;
