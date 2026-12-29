package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.AddJobStimulusPeriodRequest;
import generated.se.sundsvall.lifecareintegrator.JobStimulusPeriod;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareJobStimulusPeriod;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareJobStimulusPeriodRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ErrandLifecareJobStimulusServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "MY_NAMESPACE";
	private static final String ERRAND_ID = "e1";
	private static final int SERVICE_ID = 24;

	@Mock
	private LifecareErrandService errandServiceMock;

	@Mock
	private LifecareIntegratorIntegration lifecareIntegratorIntegrationMock;

	@InjectMocks
	private ErrandLifecareJobStimulusService service;

	@Test
	void periodsReadsTheInsatsPeriods() {
		when(errandServiceMock.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(errand());
		when(lifecareIntegratorIntegrationMock.readJobStimulusPeriods(MUNICIPALITY_ID, ERRAND_ID, SERVICE_ID))
			.thenReturn(List.of(new JobStimulusPeriod().id(101).role(JobStimulusPeriod.RoleEnum.APPLICANT).fromDate(LocalDate.of(2026, 1, 1))));

		assertThat(service.periods(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID))
			.containsExactly(new LifecareJobStimulusPeriod(101, "APPLICANT", "2026-01-01", null));
	}

	@Test
	void addPeriodSendsThePeriodAndAnswersEveryPeriod() {
		final var body = new AddJobStimulusPeriodRequest().fromDate(LocalDate.of(2028, 1, 15)).toDate(LocalDate.of(2030, 1, 14));
		when(errandServiceMock.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(errand());
		when(lifecareIntegratorIntegrationMock.addJobStimulusPeriod(MUNICIPALITY_ID, ERRAND_ID, SERVICE_ID, body))
			.thenReturn(List.of(new JobStimulusPeriod().id(110).role(JobStimulusPeriod.RoleEnum.APPLICANT).fromDate(LocalDate.of(2028, 1, 15)).toDate(LocalDate.of(2030, 1, 14))));

		assertThat(service.addPeriod(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, new LifecareJobStimulusPeriodRequest("2028-01-15", "2030-01-14")))
			.containsExactly(new LifecareJobStimulusPeriod(110, "APPLICANT", "2028-01-15", "2030-01-14"));
	}

	private static LifecareErrand errand() {
		return new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, SERVICE_ID, null, null, null, 2026, 9);
	}
}
