/**
 * Process service layer. Exposed so type modules can publish process events through
 * {@link se.sundsvall.caremanagement.process.service.ProcessEventPublisher}, and tell a call from pw-drakel through
 * {@link se.sundsvall.caremanagement.process.service.ProcessServiceSender}.
 */
@NamedInterface("service")
package se.sundsvall.caremanagement.process.service;

import org.springframework.modulith.NamedInterface;
