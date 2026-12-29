package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import java.util.List;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareJobStimulusPeriod;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareJobStimulusPeriodRequest;

import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareJobStimulusMapper.toAddRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareJobStimulusMapper.toJobStimulusPeriods;

/**
 * The jobbstimulans periods of an errand's sökande and medsökande, read from and added to the insats in Lifecare, the
 * register of record.
 */
@Service
public class ErrandLifecareJobStimulusService {

	private final LifecareErrandService errandService;
	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;

	ErrandLifecareJobStimulusService(final LifecareErrandService errandService, final LifecareIntegratorIntegration lifecareIntegratorIntegration) {
		this.errandService = errandService;
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
	}

	/**
	 * The periods on the errand's insats.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the sökandes and the medsökandes periods
	 */
	public List<LifecareJobStimulusPeriod> periods(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toJobStimulusPeriods(lifecareIntegratorIntegration.readJobStimulusPeriods(municipalityId, errand.errandId(), errand.requireServiceId()));
	}

	/**
	 * Adds a period for the sökande. lifecare-integrator keeps the other periods and, when no end is given, sets
	 * Lifecare's end for the start.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @param  request        the new period
	 * @return                every period after the save
	 */
	public List<LifecareJobStimulusPeriod> addPeriod(final String municipalityId, final String namespace, final String errandId, final LifecareJobStimulusPeriodRequest request) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toJobStimulusPeriods(lifecareIntegratorIntegration.addJobStimulusPeriod(municipalityId, errand.errandId(), errand.requireServiceId(), toAddRequest(request)));
	}
}
