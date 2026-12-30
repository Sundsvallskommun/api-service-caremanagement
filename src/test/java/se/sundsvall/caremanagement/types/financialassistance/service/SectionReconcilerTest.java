package se.sundsvall.caremanagement.types.financialassistance.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FaNormExpenseRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FaNormIncomeRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.FaNormPersonRepository;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaNormExpenseEntity;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaNormIncomeEntity;
import se.sundsvall.caremanagement.types.financialassistance.integration.db.model.FaNormPersonEntity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.ORIGIN_APPLICATION;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.ORIGIN_CASEWORKER;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.ORIGIN_SYSTEM;
import static se.sundsvall.caremanagement.types.financialassistance.service.CalculationConstants.ROLE_CHILD;

@ExtendWith(MockitoExtension.class)
class SectionReconcilerTest {

	private static final String ERRAND_ID = "errand-1";

	@Mock
	private FaNormPersonRepository personRepositoryMock;
	@Mock
	private FaNormIncomeRepository incomeRepositoryMock;
	@Mock
	private FaNormExpenseRepository expenseRepositoryMock;

	@InjectMocks
	private SectionReconciler sectionReconciler;

	@Test
	void freshSystemRowWithNoMatchIsInsertedAndReportedAsAdded() {
		final var fresh = systemRow(20, "Bostadsbidrag", "1850");
		when(incomeRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(List.of());

		final var diff = sectionReconciler.reconcileIncomes(ERRAND_ID, List.of(fresh));

		assertThat(diff.added()).containsExactly("Bostadsbidrag");
		assertThat(diff.dropped()).isEmpty();
		verify(incomeRepositoryMock).save(fresh);
	}

	@Test
	void applicationRowsAreReconciledApartFromTheSsbtekRowsAndNeverReported() {
		final var existingSsbtek = systemRow(4, "Underhållsstöd", "1250");
		final var existingApplication = applicationRow(4, "Underhållsstöd", "500");
		final var droppedApplication = applicationRow(40, "Övriga inkomster", "100");
		final var freshSsbtek = systemRow(4, "Underhållsstöd", "1300");
		final var freshApplication = applicationRow(4, "Underhållsstöd", "600");
		final var newApplication = applicationRow(30, "Swish/Insättningar/Överföringar", "599");
		when(incomeRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(new ArrayList<>(List.of(existingSsbtek, existingApplication, droppedApplication)));

		final var diff = sectionReconciler.reconcileIncomes(ERRAND_ID, List.of(freshSsbtek, freshApplication, newApplication));

		assertThat(diff.added()).isEmpty();
		assertThat(diff.dropped()).isEmpty();
		assertThat(existingSsbtek.getApplicantProcessAmount()).isEqualByComparingTo("1300");
		assertThat(existingApplication.getApplicantProcessAmount()).isEqualByComparingTo("600");
		verify(incomeRepositoryMock).save(existingSsbtek);
		verify(incomeRepositoryMock).save(existingApplication);
		verify(incomeRepositoryMock).save(newApplication);
		verify(incomeRepositoryMock, never()).save(freshSsbtek);
		verify(incomeRepositoryMock, never()).save(freshApplication);
	}

	@Test
	void matchedSystemRowRefreshesTheProcessColumnAndPreservesTheCaseworkerValue() {
		final var existing = systemRow(20, "Bostadsbidrag", "1850").withApplicantCaseworkerAmount(new BigDecimal("1900")).withNote("ok");
		final var fresh = systemRow(20, "Bostadsbidrag", "2000");
		when(incomeRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(new ArrayList<>(List.of(existing)));

		final var diff = sectionReconciler.reconcileIncomes(ERRAND_ID, List.of(fresh));

		assertThat(diff.added()).isEmpty();
		assertThat(diff.dropped()).isEmpty();
		assertThat(existing.getApplicantProcessAmount()).isEqualByComparingTo("2000");
		assertThat(existing.getApplicantCaseworkerAmount()).isEqualByComparingTo("1900");
		assertThat(existing.getNote()).isEqualTo("ok");
		verify(incomeRepositoryMock).save(existing);
	}

	@Test
	void softDeletedSystemRowStaysDeletedAndIsNotResurrected() {
		final var existing = systemRow(20, "Bostadsbidrag", "1850").withDeleted(true);
		final var fresh = systemRow(20, "Bostadsbidrag", "2000");
		when(incomeRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(new ArrayList<>(List.of(existing)));

		final var diff = sectionReconciler.reconcileIncomes(ERRAND_ID, List.of(fresh));

		assertThat(diff.added()).isEmpty();
		assertThat(existing.isDeleted()).isTrue();
		assertThat(existing.getApplicantProcessAmount()).isEqualByComparingTo("2000");
		verify(incomeRepositoryMock).save(existing);
	}

	@Test
	void caseworkerAddedRowIsNeverMatchedOrRefreshedByTheProcess() {
		final var caseworkerRow = systemRow(20, "Bostadsbidrag", null).withOrigin(ORIGIN_CASEWORKER).withApplicantCaseworkerAmount(new BigDecimal("500"));
		final var fresh = systemRow(20, "Bostadsbidrag", "2000");
		when(incomeRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(new ArrayList<>(List.of(caseworkerRow)));

		final var diff = sectionReconciler.reconcileIncomes(ERRAND_ID, List.of(fresh));

		assertThat(diff.added()).containsExactly("Bostadsbidrag");
		assertThat(caseworkerRow.getApplicantProcessAmount()).isNull();
		verify(incomeRepositoryMock).save(fresh);
		verify(incomeRepositoryMock, never()).save(caseworkerRow);
	}

	@Test
	void systemRowThatDisappearsFromTheFreshSetIsKeptAndReportedAsDropped() {
		final var existing = systemRow(20, "Bostadsbidrag", "1850");
		when(incomeRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(new ArrayList<>(List.of(existing)));

		final var diff = sectionReconciler.reconcileIncomes(ERRAND_ID, List.of());

		assertThat(diff.dropped()).containsExactly("Bostadsbidrag");
		assertThat(diff.added()).isEmpty();
		verify(incomeRepositoryMock, never()).save(existing);
	}

	@Test
	void reconcilePersonsRefreshesTheNormAmount() {
		final var existing = FaNormPersonEntity.create().withOrigin(ORIGIN_SYSTEM).withRole(ROLE_CHILD).withPartyId("f47ac10b-58cc-4372-a567-0e02b2c3d479")
			.withName("Alva Alvsson").withProcessDays(30).withIncluded(true).withAmount(new BigDecimal("1431.00")).withCaseworkerDays(15);
		final var fresh = FaNormPersonEntity.create().withOrigin(ORIGIN_SYSTEM).withRole(ROLE_CHILD).withPartyId("f47ac10b-58cc-4372-a567-0e02b2c3d479")
			.withName("Alva Alvsson").withProcessDays(30).withIncluded(true).withAmount(new BigDecimal("1512.00"));
		when(personRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(new ArrayList<>(List.of(existing)));

		final var diff = sectionReconciler.reconcilePersons(ERRAND_ID, List.of(fresh));

		assertThat(diff.added()).isEmpty();
		assertThat(existing.getAmount()).isEqualByComparingTo("1512.00");
		assertThat(existing.getCaseworkerDays()).isEqualTo(15);
		verify(personRepositoryMock).save(existing);
	}

	@Test
	void reconcilePersonsKeepsChildrenWithoutPartyIdDistinct() {
		when(personRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(List.of());

		final var child1 = FaNormPersonEntity.create().withOrigin(ORIGIN_SYSTEM).withRole(ROLE_CHILD).withName("Alva Alvsson").withProcessDays(30).withIncluded(true);
		final var child2 = FaNormPersonEntity.create().withOrigin(ORIGIN_SYSTEM).withRole(ROLE_CHILD).withName("Bo Bosson").withProcessDays(30).withIncluded(true);
		final var child3 = FaNormPersonEntity.create().withOrigin(ORIGIN_SYSTEM).withRole(ROLE_CHILD).withName("Cecilia Cederlund").withProcessDays(30).withIncluded(true);

		final var diff = sectionReconciler.reconcilePersons(ERRAND_ID, List.of(child1, child2, child3));

		assertThat(diff.added()).hasSize(3);
	}

	@Test
	void reconcilePersonsLabelsAddedRowsByNameAndRoleNeverByPartyId() {
		when(personRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(List.of());
		final var named = FaNormPersonEntity.create().withOrigin(ORIGIN_SYSTEM).withRole("CO_APPLICANT").withPartyId("f47ac10b-58cc-4372-a567-0e02b2c3d479")
			.withName("Karin Nilsson").withProcessDays(30).withIncluded(true);
		final var nameless = FaNormPersonEntity.create().withOrigin(ORIGIN_SYSTEM).withRole("APPLICANT").withPartyId("6f0e2b1c-1111-2222-3333-444455556666")
			.withProcessDays(30).withIncluded(true);

		final var diff = sectionReconciler.reconcilePersons(ERRAND_ID, List.of(named, nameless));

		assertThat(diff.added()).containsExactly("Karin Nilsson (Medsökande)", "Sökande");
		assertThat(diff.added()).noneMatch(label -> label.contains("f47ac10b") || label.contains("6f0e2b1c"));
	}

	@Test
	void newRowGetsTheNextPositionWhileARefreshedRowKeepsItsOwn() {
		final var existing = systemRow(20, "Bostadsbidrag", "1850").withPosition(0);
		final var refreshedFresh = systemRow(20, "Bostadsbidrag", "2000");
		final var newFresh = systemRow(99, "Underhållsstöd", "500");
		when(incomeRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(new ArrayList<>(List.of(existing)));
		when(incomeRepositoryMock.nextPositionForErrand(ERRAND_ID)).thenReturn(1);

		sectionReconciler.reconcileIncomes(ERRAND_ID, List.of(refreshedFresh, newFresh));

		assertThat(existing.getPosition()).isZero();
		assertThat(newFresh.getPosition()).isEqualTo(1);
	}

	@Test
	void reconcileExpensesRefreshesProcessColumnsButPreservesTheWriteOnceAppliedAmount() {
		final var existing = FaNormExpenseEntity.create().withOrigin(ORIGIN_SYSTEM).withCostType("HOUSING_COST")
			.withAppliedAmount(new BigDecimal("9999")).withProcessAmount(new BigDecimal("8000"));
		final var fresh = FaNormExpenseEntity.create().withOrigin(ORIGIN_SYSTEM).withCostType("HOUSING_COST")
			.withAppliedAmount(new BigDecimal("9000")).withProcessAmount(new BigDecimal("8500"));
		when(expenseRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(new ArrayList<>(List.of(existing)));

		sectionReconciler.reconcileExpenses(ERRAND_ID, List.of(fresh));

		assertThat(existing.getAppliedAmount()).isEqualByComparingTo("9999");
		assertThat(existing.getProcessAmount()).isEqualByComparingTo("8500");
		verify(expenseRepositoryMock).save(existing);
	}

	@Test
	void reconcileExpensesLabelsAddedAndDroppedRowsForTheWarnings() {
		final var existing = FaNormExpenseEntity.create().withOrigin(ORIGIN_SYSTEM).withCostType("FOOD");
		final var fresh = FaNormExpenseEntity.create().withOrigin(ORIGIN_SYSTEM).withCostType("MEDICINE").withSpecification("Glasses");
		when(expenseRepositoryMock.findByErrandId(ERRAND_ID)).thenReturn(new ArrayList<>(List.of(existing)));

		final var diff = sectionReconciler.reconcileExpenses(ERRAND_ID, List.of(fresh));

		assertThat(diff.added()).containsExactly("Medicin – Glasses");
		assertThat(diff.dropped()).containsExactly("FOOD");
		verify(expenseRepositoryMock).save(fresh);
	}

	private static FaNormIncomeEntity applicationRow(final Integer typeId, final String typeName, final String processAmount) {
		return systemRow(typeId, typeName, processAmount).withOrigin(ORIGIN_APPLICATION);
	}

	private static FaNormIncomeEntity systemRow(final Integer typeId, final String typeName, final String processAmount) {
		return FaNormIncomeEntity.create()
			.withOrigin(ORIGIN_SYSTEM)
			.withTypeId(typeId)
			.withTypeName(typeName)
			.withApplicantProcessAmount(Optional.ofNullable(processAmount).map(BigDecimal::new).orElse(null));
	}
}
