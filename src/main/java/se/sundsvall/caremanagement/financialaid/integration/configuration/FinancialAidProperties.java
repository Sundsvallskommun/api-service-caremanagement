package se.sundsvall.caremanagement.financialaid.integration.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("integration.financial-aid")
public record FinancialAidProperties(@DefaultValue("5") int connectTimeout, @DefaultValue("30") int readTimeout) {
}
