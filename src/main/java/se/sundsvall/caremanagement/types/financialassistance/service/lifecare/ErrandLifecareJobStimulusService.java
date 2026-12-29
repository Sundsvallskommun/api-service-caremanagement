package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import java.util.List;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareJobStimulusPeriod;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareJobStimulusPeriodRequest;

import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareJobStimulusMapper.toAddRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareJobStimulusMapper.toJobStimulusPeriods;

@Service
public class ErrandLifecareJobStimulusService {

	private final LifecareErrandService errandService;
	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;

	ErrandLifecareJobStimulusService(final LifecareErrandService errandService, final LifecareIntegratorIntegration lifecareIntegratorIntegration) {
		this.errandService = errandService;
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
	}

	public List<LifecareJobStimulusPeriod> periods(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toJobStimulusPeriods(lifecareIntegratorIntegration.readJobStimulusPeriods(municipalityId, errand.errandId(), errand.requireServiceId()));
	}

	public List<LifecareJobStimulusPeriod> addPeriod(final String municipalityId, final String namespace, final String errandId, final LifecareJobStimulusPeriodRequest request) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toJobStimulusPeriods(lifecareIntegratorIntegration.addJobStimulusPeriod(municipalityId, errand.errandId(), errand.requireServiceId(), toAddRequest(request)));
	}
}
