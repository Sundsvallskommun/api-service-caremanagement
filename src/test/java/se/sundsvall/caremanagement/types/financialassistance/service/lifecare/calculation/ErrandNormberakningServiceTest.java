package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation;

import generated.se.sundsvall.lifecareintegrator.NormCalculation;
import generated.se.sundsvall.lifecareintegrator.NormCalculationCatalogue;
import generated.se.sundsvall.lifecareintegrator.NormCalculationChange;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormExpenseInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormHeaderInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormIncomeInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormPersonInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningRowInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningTypeOption;
import se.sundsvall.caremanagement.types.financialassistance.service.FinancialAssistanceCalculationService;
import se.sundsvall.caremanagement.types.financialassistance.service.FinancialAssistanceDraftRowService;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareErrand;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareErrandService;
import se.sundsvall.dept44.problem.Problem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_GATEWAY;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.CalculationFixtures.catalogue;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.CalculationFixtures.draft;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.CalculationFixtures.savedCalculation;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ErrandNormberakningServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String ERRAND_ID = "e1";
	private static final String ROW_ID = "cb20c51f-fcf3-42c0-b613-de563634a8ec";
	private static final LifecareErrand UNLINKED = new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 1, null, null, null, 2026, 9);
	private static final LifecareErrand LINKED = new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, 1, 30, null, null, 2026, 9);

	@Mock
	private LifecareErrandService errandService;
	@Mock
	private LifecareIntegratorIntegration lifecareIntegratorIntegrationMock;
	@Mock
	private NormberakningDraftReader draftReader;
	@Mock
	private FinancialAssistanceCalculationService calculationService;
	@Mock
	private FinancialAssistanceDraftRowService draftRowService;

	@InjectMocks
	private ErrandNormberakningService service;

	@Captor
	private ArgumentCaptor<NormCalculationChange> changeCaptor;

	private void errandIs(final LifecareErrand errand) {
		when(errandService.load(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(errand);
	}

	/** The change the service sent lifecare-integrator for beräkning 30. */
	private NormCalculationChange sentChange() {
		verify(lifecareIntegratorIntegrationMock).changeNormCalculation(eq(MUNICIPALITY_ID), eq(ERRAND_ID), eq(30), changeCaptor.capture());
		return changeCaptor.getValue();
	}

	@Test
	void showsCaremsDraftUntilTheBeräkningIsSavedInLifecare() {
		errandIs(UNLINKED);
		final var draft = draft();
		when(draftReader.read(UNLINKED)).thenReturn(draft);
		when(draftReader.personalNumbersOf(UNLINKED, draft)).thenReturn(Map.of("p1", "880209-T050"));

		final var view = service.readDraft(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(view.getSource()).isEqualTo("CAREM");
		assertThat(view.getNormId()).isEqualTo(1);
		assertThat(view.getPersons().getFirst().getPersonalNumber()).isEqualTo("880209-T050");
		verifyNoInteractions(lifecareIntegratorIntegrationMock);
	}

	@Test
	void showsLifecaresBeräkningOnceItIsSavedThereWithTheMembersPersonnummer() {
		errandIs(LINKED);
		when(lifecareIntegratorIntegrationMock.readNormCalculation(MUNICIPALITY_ID, ERRAND_ID, 30)).thenReturn(savedCalculation());
		when(draftReader.personalNumbers(MUNICIPALITY_ID, Arrays.asList("p1", null))).thenReturn(Map.of("p1", "880209-T050"));

		final var view = service.readDraft(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(view.getSource()).isEqualTo("LIFECARE");
		assertThat(view.getApplicationMonth()).isEqualTo("2026-09");
		assertThat(view.getPersons().getFirst().getPersonalNumber()).isEqualTo("880209-T050");
		verify(draftReader, never()).read(any());
	}

	@Test
	void offersCaremsTypesAndLifecaresNormsBeforeTheBeräkningIsInLifecare() {
		errandIs(UNLINKED);
		when(lifecareIntegratorIntegrationMock.readNormCalculationCatalogue(MUNICIPALITY_ID, ERRAND_ID, 1)).thenReturn(catalogue());

		final var types = service.types(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(types.getNorms()).extracting(NormberakningTypeOption::getCode, NormberakningTypeOption::getDisplayName)
			.containsExactly(tuple("1", "Riksnorm 2026"), tuple("3", "Nettonorm 2026"));
		assertThat(types.getIncomeTypes()).isNotEmpty();
		assertThat(types.getCostTypes()).isNotEmpty().extracting(NormberakningTypeOption::getDisplayName).contains("Boendekostnad");
		assertThat(types.getLivingCostTypes()).isNotEmpty().doesNotContainAnyElementsOf(types.getCostTypes());
	}

	@Test
	void offersNoNormsWhenLifecareCannotSayOrThereIsNoInsats() {
		errandIs(UNLINKED);
		when(lifecareIntegratorIntegrationMock.readNormCalculationCatalogue(MUNICIPALITY_ID, ERRAND_ID, 1)).thenThrow(Problem.valueOf(BAD_GATEWAY, "down"));

		assertThat(service.types(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID).getNorms()).isEmpty();

		errandIs(new LifecareErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, null, null, null, null, null, null));
		assertThat(service.types(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID).getNorms()).isEmpty();
	}

	@Test
	void offersLifecaresOwnCatalogueOnceTheBeräkningIsSavedThere() {
		errandIs(LINKED);
		when(lifecareIntegratorIntegrationMock.readNormCalculation(MUNICIPALITY_ID, ERRAND_ID, 30)).thenReturn(savedCalculation());

		final var types = service.types(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		assertThat(types.getIncomeTypes()).extracting(NormberakningTypeOption::getDisplayName).containsExactly("Lön efter skatt", "Aktivitetsstöd");
		assertThat(types.getLivingCostTypes()).extracting(NormberakningTypeOption::getDisplayName).containsExactly("Tandvård");
		verify(lifecareIntegratorIntegrationMock, never()).readNormCalculationCatalogue(anyString(), anyString(), anyInt());
	}

	@Test
	void offersNothingWhenTheSavedBeräkningComesWithoutACatalogue() {
		errandIs(LINKED);
		when(lifecareIntegratorIntegrationMock.readNormCalculation(MUNICIPALITY_ID, ERRAND_ID, 30)).thenReturn(new NormCalculation());

		assertThat(service.types(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID).getNorms()).isEmpty();
	}

	@Test
	void changesTheHeaderInCaremsDraftOrInLifecare() {
		final var input = NormHeaderInput.create().withNormId(1).withHasCustomHouseholdSize(true).withHouseholdSize(3);
		errandIs(UNLINKED);

		service.updateHeader(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, input);

		verify(calculationService).patchDraftHeader(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, input);
		verifyNoInteractions(lifecareIntegratorIntegrationMock);

		errandIs(LINKED);
		service.updateHeader(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, input);

		assertThat(sentChange().getHeader().getHouseholdSize()).isEqualTo(3);
	}

	@Test
	void addsARowInCaremsDraftBeforeTheBeräkningIsSavedInLifecare() {
		errandIs(UNLINKED);
		final var input = NormberakningRowInput.create().withTypeName("Lön").withApplicantCaseworkerAmount(BigDecimal.valueOf(100)).withCostType("RENT").withName("Barn");

		service.addRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "incomes", input);
		service.addRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "expenses", input);
		service.addRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "persons", input);

		final var income = ArgumentCaptor.forClass(NormIncomeInput.class);
		final var expense = ArgumentCaptor.forClass(NormExpenseInput.class);
		final var person = ArgumentCaptor.forClass(NormPersonInput.class);
		verify(draftRowService).addDraftIncome(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(ERRAND_ID), income.capture());
		verify(draftRowService).addDraftExpense(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(ERRAND_ID), expense.capture());
		verify(draftRowService).addDraftPerson(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(ERRAND_ID), person.capture());
		assertThat(income.getValue().getTypeName()).isEqualTo("Lön");
		assertThat(expense.getValue().getCostType()).isEqualTo("RENT");
		assertThat(person.getValue().getName()).isEqualTo("Barn");
		verifyNoInteractions(lifecareIntegratorIntegrationMock);
	}

	@Test
	void addsAnIncomeInLifecareByTheTypeNameGiven() {
		errandIs(LINKED);

		service.addRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "incomes", NormberakningRowInput.create().withTypeName("Aktivitetsstöd").withApplicantCaseworkerAmount(BigDecimal.ONE));

		final var income = sentChange().getIncome();
		assertThat(income.getAction()).isEqualTo("add");
		assertThat(income.getTypeName()).isEqualTo("Aktivitetsstöd");
		verify(lifecareIntegratorIntegrationMock, never()).readNormCalculation(anyString(), anyString(), anyInt());
		verifyNoInteractions(draftRowService);
	}

	@Test
	void looksUpTheIncomeTypesNameWhenOnlyItsIdIsGiven() {
		errandIs(LINKED);
		when(lifecareIntegratorIntegrationMock.readNormCalculation(MUNICIPALITY_ID, ERRAND_ID, 30)).thenReturn(savedCalculation());

		service.addRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "incomes", NormberakningRowInput.create().withTypeId(19));

		assertThat(sentChange().getIncome().getTypeName()).isEqualTo("Aktivitetsstöd");
	}

	@Test
	void refusesAnIncomeTypeLifecareDoesNotHave() {
		errandIs(LINKED);
		when(lifecareIntegratorIntegrationMock.readNormCalculation(MUNICIPALITY_ID, ERRAND_ID, 30)).thenReturn(new NormCalculation().catalogue(new NormCalculationCatalogue()));

		assertThatThrownBy(() -> service.addRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "incomes", NormberakningRowInput.create().withTypeId(99)))
			.hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT)
			.hasMessageContaining("99");
		assertThatThrownBy(() -> service.addRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "incomes", NormberakningRowInput.create()))
			.hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT);
		verify(lifecareIntegratorIntegrationMock, never()).changeNormCalculation(anyString(), anyString(), anyInt(), any());
	}

	@Test
	void addsAnUtgiftInLifecareOnceSavedThere() {
		errandIs(LINKED);

		service.addRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "expenses", NormberakningRowInput.create().withCostType("3").withCaseworkerAmount(BigDecimal.TEN));

		assertThat(sentChange().getExpense().getTypeId()).isEqualTo(3);
	}

	@Test
	void leavesAddingAPersonToLifecare() {
		errandIs(LINKED);

		assertThatThrownBy(() -> service.addRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "persons", NormberakningRowInput.create()))
			.hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT)
			.hasMessageContaining("Personer läggs till i hushållet i Lifecare");
		verifyNoInteractions(lifecareIntegratorIntegrationMock, draftRowService);
	}

	@Test
	void changesARowInCaremsDraftBeforeTheBeräkningIsSavedInLifecare() {
		errandIs(UNLINKED);
		final var input = NormberakningRowInput.create().withNote("n");

		service.updateRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "incomes", ROW_ID, input);
		service.updateRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "expenses", ROW_ID, input);
		service.updateRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "persons", ROW_ID, input);

		verify(draftRowService).patchDraftIncome(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(ERRAND_ID), eq(ROW_ID), any());
		verify(draftRowService).patchDraftExpense(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(ERRAND_ID), eq(ROW_ID), any());
		verify(draftRowService).patchDraftPerson(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(ERRAND_ID), eq(ROW_ID), any());
	}

	@Test
	void changesAnIncomeInLifecareOnceSavedThere() {
		errandIs(LINKED);

		service.updateRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "incomes", "1", NormberakningRowInput.create().withApplicantCaseworkerAmount(BigDecimal.valueOf(6000)));

		assertThat(sentChange().getIncome()).extracting("action", "rowId", "amountApplicant").containsExactly("change", "1", BigDecimal.valueOf(6000));
	}

	@Test
	void changesAnUtgiftInLifecareOnceSavedThere() {
		errandIs(LINKED);

		service.updateRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "expenses", "E-3", NormberakningRowInput.create().withCaseworkerAmount(BigDecimal.valueOf(4500)));

		assertThat(sentChange().getExpense()).extracting("action", "rowId", "approvedAmount").containsExactly("change", "E-3", BigDecimal.valueOf(4500));
	}

	@Test
	void changesAMemberInLifecareOnceSavedThere() {
		errandIs(LINKED);

		service.updateRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "persons", "1", NormberakningRowInput.create().withCaseworkerDays(10));

		assertThat(sentChange().getMember()).extracting("rowId", "days").containsExactly("1", 10);
	}

	@Test
	void softDeletesAndRestoresARowInCaremsDraft() {
		errandIs(UNLINKED);

		service.deleteRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "incomes", ROW_ID);
		service.deleteRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "expenses", ROW_ID);
		service.deleteRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "persons", ROW_ID);
		service.restoreRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "incomes", ROW_ID);
		service.restoreRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "expenses", ROW_ID);
		service.restoreRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "persons", ROW_ID);

		verify(draftRowService).setDraftIncomeDeleted(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, ROW_ID, true);
		verify(draftRowService).setDraftExpenseDeleted(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, ROW_ID, true);
		verify(draftRowService).setDraftPersonDeleted(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, ROW_ID, true);
		verify(draftRowService).setDraftIncomeDeleted(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, ROW_ID, false);
		verify(draftRowService).setDraftExpenseDeleted(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, ROW_ID, false);
		verify(draftRowService).setDraftPersonDeleted(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, ROW_ID, false);
	}

	@Test
	void removesAnIncomeInLifecareOnceSavedThere() {
		errandIs(LINKED);

		service.deleteRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "incomes", "1");

		assertThat(sentChange().getIncome()).extracting("action", "rowId").containsExactly("remove", "1");
	}

	@Test
	void removesAnUtgiftInLifecareOnceSavedThere() {
		errandIs(LINKED);

		service.deleteRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "expenses", "S-7");

		assertThat(sentChange().getExpense()).extracting("action", "rowId").containsExactly("remove", "S-7");
	}

	@Test
	void doesNotTakeAPersonOutOfABeräkningInLifecare() {
		errandIs(LINKED);

		assertThatThrownBy(() -> service.deleteRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "persons", "1"))
			.hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT)
			.hasMessageContaining("Personer tas inte bort");
		verifyNoInteractions(lifecareIntegratorIntegrationMock);
	}

	@Test
	void hasNoRestoreForABeräkningInLifecare() {
		errandIs(LINKED);

		assertThatThrownBy(() -> service.restoreRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "incomes", "1"))
			.hasFieldOrPropertyWithValue("status", UNPROCESSABLE_CONTENT);
		verifyNoInteractions(draftRowService, lifecareIntegratorIntegrationMock);
	}

	@Test
	void refusesAnUnknownSection() {
		errandIs(UNLINKED);
		final var input = NormberakningRowInput.create();

		assertThatThrownBy(() -> service.addRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "other", input)).hasFieldOrPropertyWithValue("status", BAD_REQUEST);
		assertThatThrownBy(() -> service.updateRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "other", ROW_ID, input)).hasFieldOrPropertyWithValue("status", BAD_REQUEST);
		assertThatThrownBy(() -> service.deleteRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "other", ROW_ID)).hasFieldOrPropertyWithValue("status", BAD_REQUEST);

		errandIs(LINKED);
		assertThatThrownBy(() -> service.addRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "other", input)).hasFieldOrPropertyWithValue("status", BAD_REQUEST);
		assertThatThrownBy(() -> service.updateRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "other", ROW_ID, input)).hasFieldOrPropertyWithValue("status", BAD_REQUEST);
		assertThatThrownBy(() -> service.deleteRow(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "other", ROW_ID)).hasFieldOrPropertyWithValue("status", BAD_REQUEST);
		verify(lifecareIntegratorIntegrationMock, never()).changeNormCalculation(anyString(), anyString(), anyInt(), any());
		verifyNoInteractions(draftRowService);
	}
}
