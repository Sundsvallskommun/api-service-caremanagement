package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import java.util.List;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareReminder;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareReminderOptions;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareReminderRequest;

import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareReminderMapper.toChangeRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareReminderMapper.toCreateRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareReminderMapper.toReminderOptions;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.mapper.LifecareReminderMapper.toReminders;

@Service
public class LifecareReminderService {

	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;
	private final LifecareErrandService errandService;

	LifecareReminderService(final LifecareIntegratorIntegration lifecareIntegratorIntegration, final LifecareErrandService errandService) {
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
		this.errandService = errandService;
	}

	public List<LifecareReminder> list(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toReminders(lifecareIntegratorIntegration.readReminders(municipalityId, errand.errandId(), errand.requireServiceId()));
	}

	public LifecareReminderOptions options(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toReminderOptions(lifecareIntegratorIntegration.readReminderOptions(municipalityId, errand.errandId(), errand.requireServiceId()));
	}

	public void create(final String municipalityId, final String namespace, final String errandId, final LifecareReminderRequest request) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var body = toCreateRequest(errandService.applicantPartyId(errand), request);
		lifecareIntegratorIntegration.createReminder(municipalityId, errand.errandId(), errand.requireServiceId(), body);
	}

	public void update(final String municipalityId, final String namespace, final String errandId, final int reminderId, final LifecareReminderRequest request) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		lifecareIntegratorIntegration.changeReminder(municipalityId, errand.errandId(), errand.requireServiceId(), reminderId, toChangeRequest(request));
	}

	public void remove(final String municipalityId, final String namespace, final String errandId, final int reminderId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		lifecareIntegratorIntegration.removeReminder(municipalityId, errand.errandId(), errand.requireServiceId(), reminderId);
	}
}
