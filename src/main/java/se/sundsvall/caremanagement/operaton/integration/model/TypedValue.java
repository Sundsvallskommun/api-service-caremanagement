package se.sundsvall.caremanagement.operaton.integration.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * A variable or a decision output as Operaton's REST API carries it: the value with its type name, such as
 * {@code String}, {@code Integer} or {@code Null}.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TypedValue(Object value, String type) {
}
