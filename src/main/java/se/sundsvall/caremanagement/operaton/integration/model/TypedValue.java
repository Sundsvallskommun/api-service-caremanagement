package se.sundsvall.caremanagement.operaton.integration.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TypedValue(Object value, String type) {
}
