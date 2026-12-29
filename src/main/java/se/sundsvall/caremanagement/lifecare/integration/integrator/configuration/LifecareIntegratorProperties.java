package se.sundsvall.caremanagement.lifecare.integration.integrator.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("integration.lifecare-integrator")
// The read timeout is generous on purpose: a call goes through WSO2 and then the integrator into FamilyCare, and the
// proposal reads pull whole code lists.
public record LifecareIntegratorProperties(@DefaultValue("5") int connectTimeout, @DefaultValue("60") int readTimeout) {
}
