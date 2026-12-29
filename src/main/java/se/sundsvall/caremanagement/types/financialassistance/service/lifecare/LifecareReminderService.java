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

/**
 * The bevakningar on an errand's insats in Lifecare, read and written through lifecare-integrator, which checks the
 * codes and dates and that a bevakning is on the insats.
 */
@Service
public class LifecareReminderService {

	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;
	private final LifecareErrandService errandService;

	LifecareReminderService(final LifecareIntegratorIntegration lifecareIntegratorIntegration, final LifecareErrandService errandService) {
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
		this.errandService = errandService;
	}

	/**
	 * The bevakningar on the errand's insats, and on the beslut and aktualiseringar under it, soonest first.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the bevakningar
	 */
	public List<LifecareReminder> list(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toReminders(lifecareIntegratorIntegration.readReminders(municipalityId, errand.errandId(), errand.requireServiceId()));
	}

	/**
	 * The priorities and statuses a bevakning can have, and what Lifecare proposes for a new one.
	 *
	 * @param  municipalityId the municipality
	 * @param  namespace      the namespace
	 * @param  errandId       the errand
	 * @return                the options
	 */
	public LifecareReminderOptions options(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		return toReminderOptions(lifecareIntegratorIntegration.readReminderOptions(municipalityId, errand.errandId(), errand.requireServiceId()));
	}

	/**
	 * Creates a bevakning on the errand's insats in Lifecare, for the applicant. Not idempotent: a second call creates a
	 * second bevakning.
	 *
	 * @param municipalityId the municipality
	 * @param namespace      the namespace
	 * @param errandId       the errand
	 * @param request        the bevakning
	 */
	public void create(final String municipalityId, final String namespace, final String errandId, final LifecareReminderRequest request) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		final var body = toCreateRequest(errandService.applicantPartyId(errand), request);
		lifecareIntegratorIntegration.createReminder(municipalityId, errand.errandId(), errand.requireServiceId(), body);
	}

	/**
	 * Changes a bevakning on the errand's insats: its date, text, priority or status, which is also how one is marked
	 * done.
	 *
	 * @param municipalityId the municipality
	 * @param namespace      the namespace
	 * @param errandId       the errand
	 * @param reminderId     the Lifecare reminder id
	 * @param request        the change
	 */
	public void update(final String municipalityId, final String namespace, final String errandId, final int reminderId, final LifecareReminderRequest request) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		lifecareIntegratorIntegration.changeReminder(municipalityId, errand.errandId(), errand.requireServiceId(), reminderId, toChangeRequest(request));
	}

	/**
	 * Removes a bevakning from the errand's insats in Lifecare.
	 *
	 * @param municipalityId the municipality
	 * @param namespace      the namespace
	 * @param errandId       the errand
	 * @param reminderId     the Lifecare reminder id
	 */
	public void remove(final String municipalityId, final String namespace, final String errandId, final int reminderId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		lifecareIntegratorIntegration.removeReminder(municipalityId, errand.errandId(), errand.requireServiceId(), reminderId);
	}
}
