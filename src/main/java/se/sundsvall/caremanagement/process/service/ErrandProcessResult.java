package se.sundsvall.caremanagement.process.service;

import se.sundsvall.caremanagement.process.api.model.ErrandProcess;

/**
 * @param process the process as it stands after the report
 * @param created whether the report created the row
 */
public record ErrandProcessResult(ErrandProcess process, boolean created) {
}
