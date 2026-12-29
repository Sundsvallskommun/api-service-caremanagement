package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareJobStimulusPeriod;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareJobStimulusPeriodRequest;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.MissingNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecarePaymentFixtures.json;

@ExtendWith(MockitoExtension.class)
class ErrandLifecareJobStimulusServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String ERRAND_ID = "e1";
	private static final LifecareErrand ERRAND = new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 1, null, null, null, 2026, 9);

	@Mock
	private LifecareErrandService errandService;
	@Mock
	private LifecareIntegratorIntegration lifecareIntegratorIntegrationMock;

	@InjectMocks
	private ErrandLifecareJobStimulusService service;

	@Captor
	private ArgumentCaptor<JsonNode> bodyCaptor;

	/** The fixture's sökande with a medsökande who has no periods yet, as Lifecare holds such a household. */
	private static final String WITH_CO_APPLICANT = LifecareJobStimulusMapperTest.CURRENT
		.replace("\"coApplicant\": null", "\"coApplicant\": { \"periods\": [], \"personId\": \"20120505T020\", \"name\": \"Jeppson, Medsökande\", \"personIdFormatted\": \"120505-T020\" }")
		.replace("\"hasCoApplicant\": false", "\"hasCoApplicant\": true");

	@Test
	void periods() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readJobStimulus(ERRAND_ID, 1)).thenReturn(json(LifecareJobStimulusMapperTest.CURRENT));

		final var periods = service.periods(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(periods).hasSize(3).first().isEqualTo(new LifecareJobStimulusPeriod(101, "APPLICANT", "2021-01-01", "2021-12-31"));
	}

	@Test
	void addPeriodWithTheEndLifecaresTwoYearRuleGivesSendingEveryExistingPeriodBack() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readJobStimulus(ERRAND_ID, 1)).thenReturn(json(LifecareJobStimulusMapperTest.CURRENT));
		when(lifecareIntegratorIntegrationMock.readJobStimulusEndDate(ERRAND_ID, "2028-01-15")).thenReturn(json("\"2030-01-14\""));
		when(lifecareIntegratorIntegrationMock.saveJobStimulus(eq(ERRAND_ID), any())).thenReturn(json(LifecareJobStimulusMapperTest.CURRENT));

		final var periods = service.addPeriod(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, new LifecareJobStimulusPeriodRequest("2028-01-15", null, null));

		assertThat(periods).hasSize(3);
		verify(lifecareIntegratorIntegrationMock).saveJobStimulus(eq(ERRAND_ID), bodyCaptor.capture());
		final var sent = bodyCaptor.getValue().get("applicant").get("periods");
		assertThat(sent.values()).extracting(period -> period.get("fromDate").asString()).containsExactly("2021-01-01", "2022-07-08", "2026-01-01", "2028-01-15");
		assertThat(sent.get(3).get("toDate").asString()).isEqualTo("2030-01-14");
	}

	@Test
	void addPeriodWithTheCaseworkersEnd() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readJobStimulus(ERRAND_ID, 1)).thenReturn(json(LifecareJobStimulusMapperTest.CURRENT));
		when(lifecareIntegratorIntegrationMock.saveJobStimulus(eq(ERRAND_ID), any())).thenReturn(MissingNode.getInstance());

		assertThat(service.addPeriod(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, new LifecareJobStimulusPeriodRequest("2028-01-15", "2028-12-31", null))).isEmpty();

		verify(lifecareIntegratorIntegrationMock, never()).readJobStimulusEndDate(eq(ERRAND_ID), anyString());
		verify(lifecareIntegratorIntegrationMock).saveJobStimulus(eq(ERRAND_ID), bodyCaptor.capture());
		assertThat(bodyCaptor.getValue().get("applicant").get("periods").get(3).get("toDate").asString()).isEqualTo("2028-12-31");
	}

	@Test
	void addPeriodForTheMedsokandeSendsBothPersonsPeriods() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readJobStimulus(ERRAND_ID, 1)).thenReturn(json(WITH_CO_APPLICANT));
		when(lifecareIntegratorIntegrationMock.saveJobStimulus(eq(ERRAND_ID), any())).thenReturn(json(WITH_CO_APPLICANT));

		service.addPeriod(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, new LifecareJobStimulusPeriodRequest("2026-09-01", "2028-08-31", "CO_APPLICANT"));

		verify(lifecareIntegratorIntegrationMock).saveJobStimulus(eq(ERRAND_ID), bodyCaptor.capture());
		assertThat(bodyCaptor.getValue().get("coApplicant").get("periods").values()).extracting(period -> period.get("fromDate").asString()).containsExactly("2026-09-01");
		assertThat(bodyCaptor.getValue().get("applicant").get("periods").size()).isEqualTo(3);
	}

	@Test
	void addPeriodForAMedsokandeTheInsatsDoesNotHaveIsRefused() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readJobStimulus(ERRAND_ID, 1)).thenReturn(json(LifecareJobStimulusMapperTest.CURRENT));

		assertThatThrownBy(() -> service.addPeriod(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, new LifecareJobStimulusPeriodRequest("2026-09-01", "2028-08-31", "CO_APPLICANT")))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(UNPROCESSABLE_CONTENT));
		verify(lifecareIntegratorIntegrationMock, never()).saveJobStimulus(eq(ERRAND_ID), any());
	}

	@Test
	void addPeriodFailsWhenLifecareGivesNoEndDate() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readJobStimulus(ERRAND_ID, 1)).thenReturn(json(LifecareJobStimulusMapperTest.CURRENT));
		when(lifecareIntegratorIntegrationMock.readJobStimulusEndDate(ERRAND_ID, "2028-01-15")).thenReturn(MissingNode.getInstance());

		assertThatThrownBy(() -> service.addPeriod(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, new LifecareJobStimulusPeriodRequest("2028-01-15", null, null)))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY));
		verify(lifecareIntegratorIntegrationMock, never()).saveJobStimulus(eq(ERRAND_ID), any());
	}

	@Test
	void removePeriodSavesTheSetWithoutItAndAnswersWithTheNewIds() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readJobStimulus(ERRAND_ID, 1)).thenReturn(json(LifecareJobStimulusMapperTest.CURRENT));
		when(lifecareIntegratorIntegrationMock.saveJobStimulus(eq(ERRAND_ID), any())).thenReturn(json(LifecareJobStimulusMapperTest.CURRENT.replace("101", "110").replace("103", "111")));

		final var periods = service.removePeriod(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 102);

		assertThat(periods).extracting(LifecareJobStimulusPeriod::id).contains(110, 111);
		verify(lifecareIntegratorIntegrationMock).saveJobStimulus(eq(ERRAND_ID), bodyCaptor.capture());
		assertThat(bodyCaptor.getValue().get("applicant").get("periods").values()).extracting(period -> period.get("fromDate").asString())
			.containsExactly("2021-01-01", "2026-01-01");
	}

	@Test
	void removePeriodThatIsNoLongerInLifecareSavesNothing() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readJobStimulus(ERRAND_ID, 1)).thenReturn(json(LifecareJobStimulusMapperTest.CURRENT));

		assertThatThrownBy(() -> service.removePeriod(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 107))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> {
				assertThat(problem.getStatus()).isEqualTo(NOT_FOUND);
				assertThat(problem.getDetail()).contains("Läs om listan");
			});
		verify(lifecareIntegratorIntegrationMock, never()).saveJobStimulus(eq(ERRAND_ID), any());
	}

	@Test
	void removePeriodOfTheMedsokandeKeepsTheSokandes() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readJobStimulus(ERRAND_ID, 1)).thenReturn(json(WITH_CO_APPLICANT.replace("\"periods\": [], \"personId\": \"20120505T020\"",
			"\"periods\": [{ \"jobStimulusId\": 115, \"personId\": \"20120505T020\", \"fromDate\": \"2026-09-01\", \"toDate\": \"2028-08-31\", \"markedForRemoval\": false }], \"personId\": \"20120505T020\"")));
		when(lifecareIntegratorIntegrationMock.saveJobStimulus(eq(ERRAND_ID), any())).thenReturn(json(WITH_CO_APPLICANT));

		service.removePeriod(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 115);

		verify(lifecareIntegratorIntegrationMock).saveJobStimulus(eq(ERRAND_ID), bodyCaptor.capture());
		assertThat(bodyCaptor.getValue().get("coApplicant").get("periods").isEmpty()).isTrue();
		assertThat(bodyCaptor.getValue().get("applicant").get("periods").size()).isEqualTo(3);
	}

	@Test
	void removePeriodPassesLifecaresFailureOn() {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(ERRAND);
		when(lifecareIntegratorIntegrationMock.readJobStimulus(ERRAND_ID, 1)).thenReturn(json(LifecareJobStimulusMapperTest.CURRENT));
		when(lifecareIntegratorIntegrationMock.saveJobStimulus(eq(ERRAND_ID), any())).thenThrow(Problem.valueOf(BAD_GATEWAY, "Lifecare down"));

		assertThatThrownBy(() -> service.removePeriod(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 102))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY));
	}
}
