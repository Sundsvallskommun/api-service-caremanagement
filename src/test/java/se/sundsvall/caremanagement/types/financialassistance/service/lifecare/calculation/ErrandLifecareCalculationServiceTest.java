package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation;

import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import se.sundsvall.caremanagement.lifecare.professionalweb.ProfessionalWebClient;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareAccessRecorder;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareErrand;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareErrandService;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormberakningDraftReader.DraftWithNumbers;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.problem.ThrowableProblem;
import tools.jackson.databind.node.ObjectNode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.CalculationFixtures.applicantPerson;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.CalculationFixtures.draft;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.CalculationFixtures.json;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.CalculationFixtures.tree;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.CalculationJson.objects;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ErrandLifecareCalculationServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String ERRAND_ID = "e1";
	private static final LifecareErrand UNLINKED = new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 1, null, null, null, 2026, 9);
	private static final LifecareErrand LINKED = new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 1, 31, null, null, 2026, 9);

	@Mock
	private SurplusCalculationRemover surplusRemover;
	@Mock
	private LifecareErrandService errandService;
	@Mock
	private ProfessionalWebClient client;
	@Mock
	private LifecareCalculationClient calculationClient;
	@Mock
	private NormberakningDraftReader draftReader;
	@Mock
	private LifecareAccessRecorder recorder;

	@Captor
	private ArgumentCaptor<ObjectNode> bodyCaptor;

	private ErrandLifecareCalculationService service;

	/** Calculation/Create's answer (capture 2026-09-24): beräkning 31 with Lifecare's summering. */
	private static ObjectNode saved() {
		return json("""
			{"calculationId":31,"normId":1,"normText":"Riksnorm 2026","date":"2026-09-24","startDate":"2026-09-01","endDate":"2026-09-30",
			 "calculationPersons":[%s],"calculationIncomes":[],"calculationExpenses":[],"calculationSpecialExpenses":[],
			 "hasCustomHouseholdSize":false,"isFinalized":false,"updateTimestamp":"2026-09-24",
			 "calculationSummary":{"income":0,"jobStimulus":0,"jobStimulusDeduction":0,"norm":-5220,"expences":0,"sum":-5220,"specialPurpose":0,
			   "balance":-5220,"deficitSum":5220,"commonHouseholdCost":1280,"familyCost":3940}}""".formatted(applicantPerson(true, 2, 3940)));
	}

	private static ObjectNode proposal() {
		return json("""
			{"calculation":{"calculationId":0,"aktualiseringId":0,"normId":1,"normText":null,"date":"2026-09-24","startDate":"","endDate":"",
			   "calculationSummary":null,"calculationPersons":[%s],"calculationIncomes":[],"calculationExpenses":[],"calculationSpecialExpenses":[],
			   "householdSize":0,"numberOfFamilyMembers":0,"hasCustomHouseholdSize":false,"isFinalized":false,"updateTimestamp":""},
			 "norms":[{"normId":1,"name":"Riksnorm 2026"}],"incomeTypes":[{"id":27,"text":"Efterlevandestöd","isActive":true}],
			 "expenseTypes":[{"id":8,"text":"A-kasseavgift","isActive":true},{"id":3,"text":"Boendekostnad","isActive":true}],
			 "specialExpenseTypes":[{"id":7,"text":"Tandvård","isActive":true}]}""".formatted(applicantPerson(false, 0, 0)));
	}

	private static ObjectNode forEdit(final ObjectNode calculation) {
		final var forEdit = proposal();
		forEdit.set("calculation", calculation);
		return forEdit;
	}

	@BeforeEach
	void setUp() {
		service = new ErrandLifecareCalculationService(errandService, client, new LifecareCalculationEditService(calculationClient, client, recorder), draftReader, recorder, surplusRemover);
		final var draft = draft();
		when(draftReader.read(any())).thenReturn(new DraftWithNumbers(draft, Map.of("p1", "880209-T050")));
		when(client.readCalculationProposal(ERRAND_ID, 1)).thenReturn(proposal());
		when(client.readJobStimulus(ERRAND_ID, 1)).thenReturn(json("{\"applicant\":null,\"coApplicant\":null,\"hasCoApplicant\":false}"));
		when(client.placePersons(eq(ERRAND_ID), any())).thenReturn(json("{\"calculationPersons\":[" + applicantPerson(true, 2, 3940) + "]}"));
		when(calculationClient.withJobStimuli(eq(ERRAND_ID), any(), any())).thenReturn(json("{\"hasApplicantJobStimuli\":true}"));
		// No beräkning on the insats before this one unless a test says so.
		when(client.listLatestCalculations(ERRAND_ID, 1)).thenReturn(tree("[]"));
	}

	private void errandIs(final LifecareErrand errand) {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(errand);
	}

	@Test
	void createsTheBeräkningTheFirstTimePlacedOnTheNormAndLinksTheErrand() {
		errandIs(UNLINKED);
		when(client.createCalculation(eq(ERRAND_ID), eq(1), any())).thenReturn(saved());

		final var view = service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false);

		verify(client).createCalculation(eq(ERRAND_ID), eq(1), bodyCaptor.capture());
		final var body = bodyCaptor.getValue();
		assertThat(objects(body, "calculationPersons").getFirst().path("normRowId").intValue()).isEqualTo(2);
		assertThat(objects(body, "calculationPersons").getFirst().path("amount").intValue()).isEqualTo(3940);
		assertThat(body.path("hasApplicantJobStimuli").booleanValue()).isTrue();
		assertThat(body.path("startDate").stringValue()).isEqualTo("2026-09-01");
		assertThat(objects(body, "calculationIncomes")).extracting(row -> row.path("incomeCode").intValue()).containsExactly(27);
		assertThat(body.path("HouseholdSize").intValue()).isEqualTo(1);
		assertThat(body.has("aktualiseringId")).isFalse();
		verify(errandService).linkCalculation(UNLINKED, 31);
		verify(recorder).read(UNLINKED, "CALCULATION", "Läste beräkningsunderlag i Lifecare");
		verify(recorder).written(UNLINKED, "CREATE", "CALCULATION", "Sparade normberäkningen i Lifecare", "31");
		verify(client, never()).updateCalculation(eq(ERRAND_ID), anyInt(), any());
		// Lifecare's summering, signed the way the caseworker reads it.
		assertThat(view.getId()).isEqualTo(31);
		assertThat(view.getSummary().getNorm()).isEqualByComparingTo("5220");
		assertThat(view.getSummary().getFamilyCost()).isEqualByComparingTo("3940");
		assertThat(view.getSummary().getCommonHouseholdCost()).isEqualByComparingTo("1280");
		assertThat(view.getSummary().getResult()).isEqualByComparingTo("-5220");
	}

	@Test
	void createsNothingWhenTheReadOfTheUnderlagCouldNotBeLogged() {
		errandIs(UNLINKED);
		doThrow(new IllegalStateException("log down")).when(recorder).read(UNLINKED, "CALCULATION", "Läste beräkningsunderlag i Lifecare");

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false)).isInstanceOf(IllegalStateException.class);
		verify(client, never()).createCalculation(eq(ERRAND_ID), anyInt(), any());
		verify(errandService, never()).linkCalculation(any(), anyInt());
	}

	@Test
	void changesNothingWhenTheReadOfTheUnderlagCouldNotBeLogged() {
		errandIs(LINKED);
		when(client.readCalculationForEdit(ERRAND_ID, 31)).thenReturn(forEdit(saved()));
		doThrow(new IllegalStateException("log down")).when(recorder).read(LINKED, "CALCULATION", "Läste beräkningsunderlag i Lifecare");

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false)).isInstanceOf(IllegalStateException.class);
		verify(client, never()).updateCalculation(eq(ERRAND_ID), anyInt(), any());
	}

	@Test
	void changesTheSameBeräkningEveryTimeAfterNeverMakingASecondOne() {
		errandIs(LINKED);
		when(client.readCalculationForEdit(ERRAND_ID, 31)).thenReturn(forEdit(saved()));
		when(client.updateCalculation(eq(ERRAND_ID), eq(31), any())).thenReturn(saved());

		service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false);

		verify(client, never()).createCalculation(eq(ERRAND_ID), anyInt(), any());
		verify(client).updateCalculation(eq(ERRAND_ID), eq(31), bodyCaptor.capture());
		assertThat(bodyCaptor.getValue().path("calculationId").intValue()).isEqualTo(31);
		assertThat(bodyCaptor.getValue().path("HouseholdSize").intValue()).isEqualTo(1);
		verifyNoInteractions(draftReader);
	}

	@Test
	void savesAsSlutligWithIsFinalizedOnTheSameBeräkning() {
		errandIs(LINKED);
		when(client.readCalculationForEdit(ERRAND_ID, 31)).thenReturn(forEdit(saved()));
		when(client.updateCalculation(eq(ERRAND_ID), eq(31), any())).thenReturn(saved().put("isFinalized", true));

		final var view = service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, true);

		verify(client).updateCalculation(eq(ERRAND_ID), eq(31), bodyCaptor.capture());
		assertThat(bodyCaptor.getValue().path("isFinalized").booleanValue()).isTrue();
		assertThat(view.getFinalized()).isTrue();
	}

	@Test
	void createsTheBeräkningFirstWhenSavingAsSlutligBeforeItExists() {
		errandIs(UNLINKED);
		when(client.createCalculation(eq(ERRAND_ID), eq(1), any())).thenReturn(saved());
		when(client.readCalculationForEdit(ERRAND_ID, 31)).thenReturn(forEdit(saved()));
		when(client.updateCalculation(eq(ERRAND_ID), eq(31), any())).thenReturn(saved().put("isFinalized", true));

		service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, true);

		verify(client).updateCalculation(eq(ERRAND_ID), eq(31), bodyCaptor.capture());
		assertThat(bodyCaptor.getValue().path("isFinalized").booleanValue()).isTrue();
	}

	@Test
	void refusesToChangeABeräkningSavedAsSlutlig() {
		errandIs(LINKED);
		when(client.readCalculationForEdit(ERRAND_ID, 31)).thenReturn(forEdit(saved().put("isFinalized", true)));

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false)).hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT);
		verify(client, never()).updateCalculation(eq(ERRAND_ID), anyInt(), any());
	}

	@Test
	void refusesADraftLifecareCannotTakeBeforeCreatingAnything() {
		errandIs(UNLINKED);
		when(draftReader.read(any())).thenReturn(new DraftWithNumbers(draft().withCalculationFromDate(null), Map.of()));

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false)).hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT);
		verify(client, never()).createCalculation(eq(ERRAND_ID), anyInt(), any());
	}

	@Test
	void refusesToCreateWithoutAnInsats() {
		errandIs(new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, null, null, null, null, null, null));

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false)).hasFieldOrPropertyWithValue("status", CONFLICT);
		verifyNoInteractions(client, calculationClient);
	}

	@Test
	void tellsTheCaseworkerToCheckLifecareWhenACreateGotNoAnswer() {
		errandIs(UNLINKED);
		when(client.createCalculation(eq(ERRAND_ID), eq(1), any())).thenThrow(Problem.valueOf(BAD_GATEWAY, "Lifecare could not be reached"));

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false))
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY)
			.hasMessageContaining("Kontrollera i Lifecare om den finns innan du sparar igen");
		verify(client).createCalculation(eq(ERRAND_ID), eq(1), any());
		verify(errandService, never()).linkCalculation(any(), anyInt());
	}

	@Test
	void treatsAnythingButARefusalOnCreateAsNoAnswer() {
		errandIs(UNLINKED);
		when(client.createCalculation(eq(ERRAND_ID), eq(1), any())).thenThrow(new IllegalStateException("socket closed"));

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false))
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY)
			.hasMessageContaining("Lifecare svarade inte");
	}

	@ParameterizedTest
	@ValueSource(ints = {
		400, 403, 404, 422
	})
	void passesOnLifecaresAnswerToACreateWithItsStatusAndDetail(final int status) {
		errandIs(UNLINKED);
		final var answer = Problem.valueOf(HttpStatus.valueOf(status), "Datum saknas");
		when(client.createCalculation(eq(ERRAND_ID), eq(1), any())).thenThrow(answer);

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false)).isSameAs(answer);
		verify(errandService, never()).linkCalculation(any(), anyInt());
	}

	@Test
	void saysTheBeräkningIsSurplusWhenAnotherWasLinkedFirst() {
		// The daily prepare linked its calculation first: saving again is safe, and this one is surplus in Lifecare.
		errandIs(UNLINKED);
		when(client.createCalculation(eq(ERRAND_ID), eq(1), any())).thenReturn(saved());
		doThrow(Problem.valueOf(CONFLICT, "Another calculation is linked")).when(errandService).linkCalculation(UNLINKED, 31);

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false))
			.hasFieldOrPropertyWithValue("status", CONFLICT)
			.hasMessageContaining("Beräkning 31")
			.hasMessageContaining("överflödig")
			.hasMessageContaining("ta bort den i Lifecare");
		verify(recorder).written(UNLINKED, "CREATE", "CALCULATION", "Sparade normberäkningen i Lifecare", "31");
		// Lifecare refused the removal (the mock answers false): nothing is logged as removed.
		verify(surplusRemover).remove(ERRAND_ID, 31);
		verify(recorder, never()).written(any(), eq("DELETE"), any(), any(), any());
	}

	@Test
	void removesTheSurplusBeräkningWhenAnotherWasLinkedFirst() {
		errandIs(UNLINKED);
		when(client.createCalculation(eq(ERRAND_ID), eq(1), any())).thenReturn(saved());
		doThrow(Problem.valueOf(CONFLICT, "Another calculation is linked")).when(errandService).linkCalculation(UNLINKED, 31);
		when(surplusRemover.remove(ERRAND_ID, 31)).thenReturn(true);

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false))
			.hasFieldOrPropertyWithValue("status", CONFLICT)
			.hasMessageContaining("Beräkning 31")
			.hasMessageContaining("är borttagen");
		verify(recorder).written(UNLINKED, "CREATE", "CALCULATION", "Sparade normberäkningen i Lifecare", "31");
		verify(recorder).written(UNLINKED, "DELETE", "CALCULATION", "Tog bort en överflödig normberäkning i Lifecare", "31");
	}

	@Test
	void saysTheBeräkningExistsWhenTheErrandCannotBeLinkedToIt() {
		errandIs(UNLINKED);
		when(client.createCalculation(eq(ERRAND_ID), eq(1), any())).thenReturn(saved());
		doThrow(new IllegalStateException("db down")).when(errandService).linkCalculation(UNLINKED, 31);

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false))
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY)
			.hasMessageContaining("beräkning 31")
			.hasMessageContaining("Spara inte igen");
		verify(recorder).written(UNLINKED, "CREATE", "CALCULATION", "Sparade normberäkningen i Lifecare", "31");
	}

	@Test
	void failsWhenLifecareCreatesWithoutAnswerAnId() {
		errandIs(UNLINKED);
		when(client.createCalculation(eq(ERRAND_ID), eq(1), any())).thenReturn(json("{}"));

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false))
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY)
			.hasMessageContaining("utan dess id");
		verify(errandService, never()).linkCalculation(any(), anyInt());
	}

	@Test
	void givesTheBeräkningAsLifecarePrintsIt() {
		errandIs(LINKED);
		when(client.printCalculation(ERRAND_ID, 31)).thenReturn("%PDF-1.7".getBytes());

		assertThat(service.pdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).asString().isEqualTo("%PDF-1.7");
		verify(recorder).read(LINKED, "CALCULATION", "Läste normberäkningen som PDF i Lifecare", "31");
	}

	@Test
	void servesNoPdfWhoseReadCouldNotBeLogged() {
		errandIs(LINKED);
		when(client.printCalculation(ERRAND_ID, 31)).thenReturn("%PDF-1.7".getBytes());
		doThrow(new IllegalStateException("log down")).when(recorder).read(LINKED, "CALCULATION", "Läste normberäkningen som PDF i Lifecare", "31");

		assertThatThrownBy(() -> service.pdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void hasNoPdfBeforeTheBeräkningIsSaved() {
		errandIs(UNLINKED);

		assertThatThrownBy(() -> service.pdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).hasFieldOrPropertyWithValue("status", NOT_FOUND);
		verifyNoInteractions(client, calculationClient);
	}

	@Test
	void readsTheBeräkningAsItStandsInLifecare() {
		errandIs(LINKED);
		when(client.readCalculationForEdit(ERRAND_ID, 31)).thenReturn(forEdit(saved()));

		assertThat(service.read(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).get().satisfies(view -> assertThat(view.getId()).isEqualTo(31));
		verify(recorder).read(LINKED, "CALCULATION", "Läste normberäkningen i Lifecare", "31");
	}

	@Test
	void servesNoBerakningWhoseReadCouldNotBeLogged() {
		errandIs(LINKED);
		when(client.readCalculationForEdit(ERRAND_ID, 31)).thenReturn(forEdit(saved()));
		doThrow(new IllegalStateException("log down")).when(recorder).read(LINKED, "CALCULATION", "Läste normberäkningen i Lifecare", "31");

		assertThatThrownBy(() -> service.read(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void hasNoBeräkningToShowBeforeOneIsSaved() {
		errandIs(UNLINKED);

		assertThat(service.read(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEmpty();
		verifyNoInteractions(client, calculationClient, recorder);
	}

	// ---- the previous beräkning ------------------------------------------------------------------------------------

	private static final String LISTED = """
		[{"calculationId":31,"date":"2026-09-23","startDate":"2026-09-01","endDate":"","isFinalized":true},
		 {"calculationId":1,"date":"2026-09-23","startDate":"2026-01-01","endDate":"","isFinalized":true}]""";

	@Test
	void findsThePreviousBeräkningInTheInsatssListInLifecare() {
		errandIs(LINKED);
		when(client.listLatestCalculations(ERRAND_ID, 1)).thenReturn(tree(LISTED));
		when(client.readCalculation(ERRAND_ID, 1)).thenReturn(json("{\"calculationId\":1,\"normText\":\"Riksnorm 2026\",\"startDate\":\"2026-01-01\"}"));

		final var previous = service.readPrevious(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(previous).get().satisfies(calculation -> {
			assertThat(calculation.getId()).isEqualTo(1);
			assertThat(calculation.getNorm()).isEqualTo("Riksnorm 2026");
		});
		verify(recorder).read(LINKED, "CALCULATION", "Läste insatsens normberäkningar i Lifecare");
		verify(recorder).read(LINKED, "CALCULATION", "Läste föregående normberäkning i Lifecare", "1");
		verifyNoInteractions(draftReader);
	}

	@Test
	void readsNoPreviousBerakningWhenTheReadOfTheListCouldNotBeLogged() {
		errandIs(LINKED);
		when(client.listLatestCalculations(ERRAND_ID, 1)).thenReturn(tree(LISTED));
		doThrow(new IllegalStateException("log down")).when(recorder).read(LINKED, "CALCULATION", "Läste insatsens normberäkningar i Lifecare");

		assertThatThrownBy(() -> service.readPrevious(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isInstanceOf(IllegalStateException.class);
		verify(client, never()).readCalculation(eq(ERRAND_ID), anyInt());
	}

	@Test
	void servesNoPreviousBerakningWhoseReadCouldNotBeLogged() {
		errandIs(LINKED);
		when(client.listLatestCalculations(ERRAND_ID, 1)).thenReturn(tree(LISTED));
		when(client.readCalculation(ERRAND_ID, 1)).thenReturn(json("{\"calculationId\":1,\"normText\":\"Riksnorm 2026\",\"startDate\":\"2026-01-01\"}"));
		doThrow(new IllegalStateException("log down")).when(recorder).read(LINKED, "CALCULATION", "Läste föregående normberäkning i Lifecare", "1");

		assertThatThrownBy(() -> service.readPrevious(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void takesTheErrandsPeriodFromCaremsDraftBeforeTheBeräkningIsSavedInLifecare() {
		errandIs(UNLINKED);
		when(client.listLatestCalculations(ERRAND_ID, 1)).thenReturn(tree(LISTED));
		when(draftReader.periodStart(UNLINKED)).thenReturn(Optional.of("2026-10-01"));
		when(client.readCalculation(ERRAND_ID, 31)).thenReturn(json("{\"calculationId\":31}"));

		assertThat(service.readPrevious(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).get().satisfies(calculation -> assertThat(calculation.getId()).isEqualTo(31));
		verify(client).readCalculation(ERRAND_ID, 31);
	}

	@Test
	void hasNothingToShowWhenTheInsatsHasNoBeräkningBeforeThePeriod() {
		errandIs(UNLINKED);
		when(client.listLatestCalculations(ERRAND_ID, 1)).thenReturn(tree(LISTED));
		when(draftReader.periodStart(UNLINKED)).thenReturn(Optional.of("2026-01-01"));

		assertThat(service.readPrevious(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEmpty();
		verify(client, never()).readCalculation(eq(ERRAND_ID), anyInt());
	}

	@Test
	void hasNothingToShowWithoutAnInsats() {
		errandIs(new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, null, null, null, null, null, null));

		assertThat(service.readPrevious(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEmpty();
		verifyNoInteractions(client, calculationClient, recorder);
	}

	// ---- days carried over into a new beräkning (b15) ---------------------------------------------------------------

	private static final String PREVIOUS_WITH_DAYS = """
		{"calculationId":1,"startDate":"2026-08-01","endDate":"2026-08-31","calculationPersons":[
		  {"personId":"19880209T050","included":true,"deviationDays":20,"relationType":2}]}""";

	@Test
	void carriesTheDaysOfThePreviousBeräkningIntoTheNewOne() {
		errandIs(UNLINKED);
		when(client.listLatestCalculations(ERRAND_ID, 1)).thenReturn(tree(LISTED));
		when(client.readCalculation(ERRAND_ID, 1)).thenReturn(json(PREVIOUS_WITH_DAYS));
		when(client.createCalculation(eq(ERRAND_ID), eq(1), any())).thenReturn(saved());

		service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false);

		verify(client).createCalculation(eq(ERRAND_ID), eq(1), bodyCaptor.capture());
		final var applicant = objects(bodyCaptor.getValue(), "calculationPersons").getFirst();
		assertThat(applicant.path("deviationDays").stringValue()).isEqualTo("20");
		assertThat(applicant.path("daySubscription").path("da").stringValue()).isEqualTo("20");
		// The role is today's household's, not the previous beräkning's.
		assertThat(applicant.path("relationType").intValue()).isZero();
		verify(recorder).read(UNLINKED, "CALCULATION", "Läste insatsens normberäkningar i Lifecare");
		verify(recorder).read(UNLINKED, "CALCULATION", "Läste föregående normberäkning i Lifecare", "1");
	}

	@Test
	void letsTheCaseworkersDaysOnTheDraftWinOverThePreviousBeräknings() {
		errandIs(UNLINKED);
		final var draft = draft();
		draft.getPersons().getFirst().setCaseworkerDays(12);
		when(draftReader.read(any())).thenReturn(new DraftWithNumbers(draft, Map.of("p1", "880209-T050")));
		when(client.listLatestCalculations(ERRAND_ID, 1)).thenReturn(tree(LISTED));
		when(client.readCalculation(ERRAND_ID, 1)).thenReturn(json(PREVIOUS_WITH_DAYS));
		when(client.createCalculation(eq(ERRAND_ID), eq(1), any())).thenReturn(saved());

		service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false);

		verify(client).createCalculation(eq(ERRAND_ID), eq(1), bodyCaptor.capture());
		assertThat(objects(bodyCaptor.getValue(), "calculationPersons").getFirst().path("deviationDays").stringValue()).isEqualTo("12");
	}

	@Test
	void createsTheBeräkningForTheWholePeriodWhenTheInsatsHasNoneBefore() {
		errandIs(UNLINKED);
		when(client.createCalculation(eq(ERRAND_ID), eq(1), any())).thenReturn(saved());

		service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false);

		verify(client).createCalculation(eq(ERRAND_ID), eq(1), bodyCaptor.capture());
		assertThat(objects(bodyCaptor.getValue(), "calculationPersons").getFirst().path("deviationDays").isNull()).isTrue();
		verify(client, never()).readCalculation(eq(ERRAND_ID), anyInt());
	}

	@Test
	void createsNothingWhenTheReadOfThePreviousBeräkningCouldNotBeLogged() {
		errandIs(UNLINKED);
		when(client.listLatestCalculations(ERRAND_ID, 1)).thenReturn(tree(LISTED));
		when(client.readCalculation(ERRAND_ID, 1)).thenReturn(json(PREVIOUS_WITH_DAYS));
		doThrow(new IllegalStateException("log down")).when(recorder).read(UNLINKED, "CALCULATION", "Läste föregående normberäkning i Lifecare", "1");

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false)).isInstanceOf(IllegalStateException.class);
		verify(client, never()).createCalculation(eq(ERRAND_ID), anyInt(), any());
		verify(errandService, never()).linkCalculation(any(), anyInt());
	}

	@Test
	void createsNothingWhenThePreviousBeräkningCannotBeRead() {
		errandIs(UNLINKED);
		when(client.listLatestCalculations(ERRAND_ID, 1)).thenReturn(tree(LISTED));
		when(client.readCalculation(ERRAND_ID, 1)).thenThrow(Problem.valueOf(BAD_GATEWAY, "Lifecare down"));

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false))
			.isInstanceOfSatisfying(ThrowableProblem.class, problem -> assertThat(problem.getStatus()).isEqualTo(BAD_GATEWAY));
		verify(client, never()).createCalculation(eq(ERRAND_ID), anyInt(), any());
	}
}
