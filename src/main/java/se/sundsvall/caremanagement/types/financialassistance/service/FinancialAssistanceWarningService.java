package se.sundsvall.caremanagement.types.financialassistance.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CreateWarningRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.Warning;

@Service
@Transactional
public class FinancialAssistanceWarningService {

	private final ErrandService errandService;
	private final WarningService warningService;

	FinancialAssistanceWarningService(final ErrandService errandService, final WarningService warningService) {
		this.errandService = errandService;
		this.warningService = warningService;
	}

	public Warning createWarning(final String municipalityId, final String namespace, final String errandId, final CreateWarningRequest request) {
		errandService.readErrand(municipalityId, namespace, errandId);
		return warningService.create(errandId, request.getType(), request.getSourceKey(), request.getMessage());
	}

	@Transactional(readOnly = true)
	public List<Warning> listWarnings(final String municipalityId, final String namespace, final String errandId) {
		errandService.readErrand(municipalityId, namespace, errandId);
		return warningService.list(errandId);
	}

	@Transactional(readOnly = true)
	public long countActiveWarnings(final String municipalityId, final String namespace, final String errandId) {
		errandService.readErrand(municipalityId, namespace, errandId);
		return warningService.countActive(errandId);
	}

	public Warning updateWarning(final String municipalityId, final String namespace, final String errandId, final String warningId, final String status) {
		errandService.readErrand(municipalityId, namespace, errandId);
		return warningService.updateStatus(errandId, warningId, status);
	}
}
