package se.sundsvall.caremanagement.process.integration.pwdrakel.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("integration.pw-drakel")
public record PwDrakelProperties(int connectTimeout, int readTimeout) {
}
