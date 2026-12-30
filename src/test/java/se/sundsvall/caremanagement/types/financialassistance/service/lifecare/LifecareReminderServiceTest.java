package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.ChangeReminderRequest;
import generated.se.sundsvall.lifecareintegrator.CreateReminderRequest;
import generated.se.sundsvall.lifecareintegrator.Reminder;
import generated.se.sundsvall.lifecareintegrator.ReminderOptions;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareReminder;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareReminderRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LifecareReminderServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String ERRAND_ID = "cb20c51f-fcf3-42c0-b613-de563634a8ec";
	private static final int SERVICE_ID = 2;
	private static final LifecareErrand ERRAND = new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, SERVICE_ID, null, null, null, 2026, 9);
	private static final LifecareReminderRequest REQUEST = LifecareReminderRequest.create().withReminderDate("2026-09-30").withText("Kontrollera hyran").withPriority(2).withStatus(3);

	@Mock
	private LifecareIntegratorIntegration lifecareIntegratorIntegrationMock;

	@Mock
	private LifecareErrandService errandServiceMock;

	@InjectMocks
	private LifecareReminderService service;

	@Test
	void listReadsTheInsatsReminders() {
		when(errandServiceMock.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readReminders(MUNICIPALITY_ID, ERRAND_ID, SERVICE_ID)).thenReturn(List.of(new Reminder().id(40).text("Hej")));

		assertThat(service.list(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).extracting(LifecareReminder::getId, LifecareReminder::getText).containsExactly(tuple(40, "Hej"));
	}

	@Test
	void optionsReadsTheInsatsOptions() {
		when(errandServiceMock.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readReminderOptions(MUNICIPALITY_ID, ERRAND_ID, SERVICE_ID)).thenReturn(new ReminderOptions().defaultStatus(3));

		assertThat(service.options(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID).getDefaultStatus()).isEqualTo(3);
	}

	@Test
	void createSendsTheReminderForTheApplicant() {
		when(errandServiceMock.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(errandServiceMock.applicantPartyId(ERRAND)).thenReturn("party-1");

		service.create(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, REQUEST);

		verify(lifecareIntegratorIntegrationMock).createReminder(MUNICIPALITY_ID, ERRAND_ID, SERVICE_ID, new CreateReminderRequest()
			.partyId("party-1").reminderDate(LocalDate.of(2026, 9, 30)).text("Kontrollera hyran").priority(2).status(3));
	}

	@Test
	void updateSendsTheChange() {
		when(errandServiceMock.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);

		service.update(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 40, REQUEST);

		verify(lifecareIntegratorIntegrationMock).changeReminder(MUNICIPALITY_ID, ERRAND_ID, SERVICE_ID, 40, new ChangeReminderRequest()
			.reminderDate(LocalDate.of(2026, 9, 30)).text("Kontrollera hyran").priority(2).status(3));
	}

	@Test
	void removeRemovesTheReminder() {
		when(errandServiceMock.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);

		service.remove(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 40);

		verify(lifecareIntegratorIntegrationMock).removeReminder(MUNICIPALITY_ID, ERRAND_ID, SERVICE_ID, 40);
	}
}
