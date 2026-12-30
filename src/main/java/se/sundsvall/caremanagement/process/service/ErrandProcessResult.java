package se.sundsvall.caremanagement.process.service;

import se.sundsvall.caremanagement.process.api.model.ErrandProcess;

public record ErrandProcessResult(ErrandProcess process, boolean created) {
}
