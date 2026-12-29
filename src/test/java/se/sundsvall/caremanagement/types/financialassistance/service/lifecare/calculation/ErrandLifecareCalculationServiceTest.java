package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation;

import generated.se.sundsvall.lifecareintegrator.Calculation;
import generated.se.sundsvall.lifecareintegrator.CreateNormCalculationRequest;
import generated.se.sundsvall.lifecareintegrator.NormCalculation;
import generated.se.sundsvall.lifecareintegrator.NormCalculationChange;
import generated.se.sundsvall.lifecareintegrator.NormCalculationMember;
import java.util.List;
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
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareErrand;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareErrandService;
import se.sundsvall.dept44.problem.Problem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.CalculationFixtures.catalogue;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.CalculationFixtures.draft;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.CalculationFixtures.savedCalculation;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ErrandLifecareCalculationServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String ERRAND_ID = "e1";
	private static final LifecareErrand UNLINKED = new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 1, null, null, null, 2026, 9);
	private static final LifecareErrand LINKED = new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 1, 30, null, null, 2026, 9);

	@Mock
	private SurplusCalculationRemover surplusRemover;
	@Mock
	private LifecareErrandService errandService;
	@Mock
	private LifecareIntegratorIntegration lifecareIntegratorIntegrationMock;
	@Mock
	private NormberakningDraftReader draftReader;

	@Captor
	private ArgumentCaptor<CreateNormCalculationRequest> createCaptor;
	@Captor
	private ArgumentCaptor<NormCalculationChange> changeCaptor;

	private ErrandLifecareCalculationService service;

	@BeforeEach
	void setUp() {
		service = new ErrandLifecareCalculationService(errandService, lifecareIntegratorIntegrationMock, draftReader, surplusRemover);
		when(draftReader.read(any())).thenReturn(draft());
		when(lifecareIntegratorIntegrationMock.readNormCalculationCatalogue(MUNICIPALITY_ID, ERRAND_ID, 1)).thenReturn(catalogue());
		when(lifecareIntegratorIntegrationMock.createNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any())).thenReturn(savedCalculation());
	}

	private void errandIs(final LifecareErrand errand) {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(errand);
	}

	@Test
	void createsTheBeräkningFromTheDraftTheFirstTimeAndLinksTheErrand() {
		errandIs(UNLINKED);

		final var view = service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false);

		assertThat(view.getId()).isEqualTo(30);
		verify(lifecareIntegratorIntegrationMock).createNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), createCaptor.capture());
		assertThat(createCaptor.getValue().getNormName()).isEqualTo("Riksnorm 2026");
		assertThat(createCaptor.getValue().getFinalize()).isFalse();
		verify(errandService).linkCalculation(UNLINKED, 30);
		verify(lifecareIntegratorIntegrationMock, never()).changeNormCalculation(anyString(), anyString(), anyInt(), any());
	}

	@Test
	void keepsLifecaresProposedNormWhenTheDraftsIsNotInTheCatalogueOrHasNone() {
		errandIs(UNLINKED);
		when(draftReader.read(any())).thenReturn(draft().withNormId(99));

		service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false);

		when(draftReader.read(any())).thenReturn(draft().withNormId(null));
		service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false);

		verify(lifecareIntegratorIntegrationMock, org.mockito.Mockito.times(2)).createNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), createCaptor.capture());
		assertThat(createCaptor.getAllValues()).extracting(CreateNormCalculationRequest::getNormName).containsOnlyNulls();
		verify(lifecareIntegratorIntegrationMock).readNormCalculationCatalogue(MUNICIPALITY_ID, ERRAND_ID, 1);
	}

	@Test
	void savesTheSameBeräkningAgainOnceLinkedNeverMakingASecondOne() {
		errandIs(LINKED);
		when(lifecareIntegratorIntegrationMock.changeNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(30), any())).thenReturn(savedCalculation());

		final var view = service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false);

		assertThat(view.getId()).isEqualTo(30);
		verify(lifecareIntegratorIntegrationMock).changeNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(30), changeCaptor.capture());
		assertThat(changeCaptor.getValue().getFinalize()).isFalse();
		verify(lifecareIntegratorIntegrationMock, never()).createNormCalculation(anyString(), anyString(), anyInt(), any());
		verifyNoInteractions(draftReader);
	}

	@Test
	void savesALinkedBeräkningAsSlutlig() {
		errandIs(LINKED);
		when(lifecareIntegratorIntegrationMock.changeNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(30), any())).thenReturn(savedCalculation().finalized(true));

		assertThat(service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, true).getFinalized()).isTrue();
		verify(lifecareIntegratorIntegrationMock).changeNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(30), changeCaptor.capture());
		assertThat(changeCaptor.getValue().getFinalize()).isTrue();
	}

	@Test
	void createsAndLinksTheBeräkningBeforeSavingItAsSlutlig() {
		errandIs(UNLINKED);
		when(lifecareIntegratorIntegrationMock.changeNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(30), any())).thenReturn(savedCalculation().finalized(true));

		assertThat(service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, true).getFinalized()).isTrue();
		final var order = org.mockito.Mockito.inOrder(lifecareIntegratorIntegrationMock, errandService);
		order.verify(lifecareIntegratorIntegrationMock).createNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), createCaptor.capture());
		order.verify(errandService).linkCalculation(UNLINKED, 30);
		order.verify(lifecareIntegratorIntegrationMock).changeNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(30), changeCaptor.capture());
		assertThat(createCaptor.getValue().getFinalize()).isFalse();
		assertThat(changeCaptor.getValue().getFinalize()).isTrue();
	}

	@Test
	void refusesToCreateWithoutAnInsats() {
		errandIs(new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, null, null, null, null, 2026, 9));

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false)).hasFieldOrPropertyWithValue("status", CONFLICT);
		verify(lifecareIntegratorIntegrationMock, never()).createNormCalculation(anyString(), anyString(), anyInt(), any());
	}

	@Test
	void tellsTheCaseworkerToCheckLifecareWhenACreateGotNoAnswer() {
		errandIs(UNLINKED);
		when(lifecareIntegratorIntegrationMock.createNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any())).thenThrow(Problem.valueOf(BAD_GATEWAY, "timeout"));

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false))
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY)
			.hasMessageContaining("Kontrollera i Lifecare");
		verify(errandService, never()).linkCalculation(any(), anyInt());
	}

	@Test
	void treatsAnythingButARefusalOnCreateAsNoAnswer() {
		errandIs(UNLINKED);
		when(lifecareIntegratorIntegrationMock.createNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any())).thenThrow(new IllegalStateException("broken pipe"));

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false))
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY)
			.hasFieldOrPropertyWithValue("detail", ErrandLifecareCalculationService.ERROR_CREATE_UNCERTAIN);
	}

	@ParameterizedTest
	@ValueSource(ints = {
		400, 403, 404, 422
	})
	void passesOnLifecareIntegratorsAnswerToACreateWithItsStatusAndDetail(final int status) {
		errandIs(UNLINKED);
		final var answer = Problem.valueOf(HttpStatus.valueOf(status), "No member is included");
		when(lifecareIntegratorIntegrationMock.createNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any())).thenThrow(answer);

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false)).isSameAs(answer);
		verify(errandService, never()).linkCalculation(any(), anyInt());
	}

	@Test
	void failsWhenLifecareCreatesWithoutAnswerAnId() {
		errandIs(UNLINKED);
		when(lifecareIntegratorIntegrationMock.createNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any())).thenReturn(new NormCalculation().calculationId(0));

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false))
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY)
			.hasFieldOrPropertyWithValue("detail", ErrandLifecareCalculationService.ERROR_NO_ID);

		when(lifecareIntegratorIntegrationMock.createNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(1), any())).thenReturn(null);
		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false)).hasFieldOrPropertyWithValue("detail", ErrandLifecareCalculationService.ERROR_NO_ID);
		verify(errandService, never()).linkCalculation(any(), anyInt());
	}

	@Test
	void saysTheBeräkningIsSurplusWhenAnotherWasLinkedFirst() {
		errandIs(UNLINKED);
		doThrow(Problem.valueOf(CONFLICT, "Another calculation is linked")).when(errandService).linkCalculation(UNLINKED, 30);

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false))
			.hasFieldOrPropertyWithValue("status", CONFLICT)
			.hasFieldOrPropertyWithValue("detail", ErrandLifecareCalculationService.ERROR_ALREADY_LINKED.formatted(30));
		verify(surplusRemover).remove(ERRAND_ID, 30);
	}

	@Test
	void removesTheSurplusBeräkningWhenAnotherWasLinkedFirst() {
		errandIs(UNLINKED);
		doThrow(Problem.valueOf(CONFLICT, "Another calculation is linked")).when(errandService).linkCalculation(UNLINKED, 30);
		when(surplusRemover.remove(ERRAND_ID, 30)).thenReturn(true);

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, true))
			.hasFieldOrPropertyWithValue("status", CONFLICT)
			.hasFieldOrPropertyWithValue("detail", ErrandLifecareCalculationService.ERROR_ALREADY_LINKED_REMOVED.formatted(30));
		verify(lifecareIntegratorIntegrationMock, never()).changeNormCalculation(anyString(), anyString(), anyInt(), any());
	}

	@Test
	void saysTheBeräkningExistsWhenTheErrandCannotBeLinkedToIt() {
		errandIs(UNLINKED);
		doThrow(new IllegalStateException("db down")).when(errandService).linkCalculation(UNLINKED, 30);

		assertThatThrownBy(() -> service.save(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, false))
			.hasFieldOrPropertyWithValue("status", BAD_GATEWAY)
			.hasMessageContaining("beräkning 30")
			.hasMessageContaining("Spara inte igen");
	}

	@Test
	void givesTheBeräkningAsLifecarePrintsIt() {
		errandIs(LINKED);
		when(lifecareIntegratorIntegrationMock.printCalculation(ERRAND_ID, 30)).thenReturn(new byte[] {
			1
		});

		assertThat(service.pdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).containsExactly(1);
	}

	@Test
	void hasNoPdfBeforeTheBeräkningIsSaved() {
		errandIs(UNLINKED);

		assertThatThrownBy(() -> service.pdf(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).hasFieldOrPropertyWithValue("status", NOT_FOUND);
	}

	@Test
	void readsTheBeräkningAsItStandsInLifecare() {
		errandIs(LINKED);
		when(lifecareIntegratorIntegrationMock.readNormCalculation(MUNICIPALITY_ID, ERRAND_ID, 30)).thenReturn(savedCalculation());

		assertThat(service.read(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).get().extracting("id", "normName").containsExactly(30, "Riksnorm 2026");
	}

	@Test
	void hasNoBeräkningToShowBeforeOneIsSaved() {
		errandIs(UNLINKED);

		assertThat(service.read(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEmpty();
		verifyNoInteractions(lifecareIntegratorIntegrationMock);
	}

	@Test
	void readsTheSökandesBeräkningBeforeTheSavedBeräkningsPeriod() {
		errandIs(LINKED);
		when(lifecareIntegratorIntegrationMock.readNormCalculation(MUNICIPALITY_ID, ERRAND_ID, 30)).thenReturn(savedCalculation());
		when(lifecareIntegratorIntegrationMock.readPreviousCalculation(MUNICIPALITY_ID, ERRAND_ID, "p1", "2026-09")).thenReturn(Optional.of(new Calculation().id(12)));

		assertThat(service.readPrevious(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).get().extracting("id").isEqualTo(12);
		verifyNoInteractions(draftReader);
	}

	@Test
	void takesThePeriodAndSökandeFromCaremsDraftBeforeTheBeräkningIsSaved() {
		errandIs(UNLINKED);
		when(draftReader.find(UNLINKED)).thenReturn(Optional.of(draft()));
		when(lifecareIntegratorIntegrationMock.readPreviousCalculation(MUNICIPALITY_ID, ERRAND_ID, "p1", "2026-09")).thenReturn(Optional.of(new Calculation().id(12)));

		assertThat(service.readPrevious(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).get().extracting("id").isEqualTo(12);
	}

	@Test
	void hasNothingToShowWhenThereIsNoBeräkningBeforeThePeriod() {
		errandIs(UNLINKED);
		when(draftReader.find(UNLINKED)).thenReturn(Optional.of(draft()));
		when(lifecareIntegratorIntegrationMock.readPreviousCalculation(MUNICIPALITY_ID, ERRAND_ID, "p1", "2026-09")).thenReturn(Optional.empty());

		assertThat(service.readPrevious(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEmpty();
	}

	@Test
	void hasNothingToShowWithoutAPeriodOrASökande() {
		errandIs(UNLINKED);
		when(draftReader.find(UNLINKED)).thenReturn(Optional.empty());
		assertThat(service.readPrevious(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEmpty();

		when(draftReader.find(UNLINKED)).thenReturn(Optional.of(draft().withPersons(null)));
		assertThat(service.readPrevious(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEmpty();

		errandIs(LINKED);
		when(lifecareIntegratorIntegrationMock.readNormCalculation(MUNICIPALITY_ID, ERRAND_ID, 30))
			.thenReturn(savedCalculation().members(List.of(new NormCalculationMember().role("applicant"), new NormCalculationMember().role("child").partyId("p2"))));
		assertThat(service.readPrevious(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEmpty();

		verify(lifecareIntegratorIntegrationMock, never()).readPreviousCalculation(anyString(), anyString(), anyString(), anyString());
	}

	@Test
	void hasNothingToShowWithoutAnInsats() {
		errandIs(new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, null, null, null, null, 2026, 9));

		assertThat(service.readPrevious(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEmpty();
		verifyNoInteractions(lifecareIntegratorIntegrationMock, draftReader);
	}
}
