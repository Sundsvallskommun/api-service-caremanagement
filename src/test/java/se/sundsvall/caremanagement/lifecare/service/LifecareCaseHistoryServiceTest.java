package se.sundsvall.caremanagement.lifecare.service;

import generated.se.sundsvall.lifecareintegrator.Calculation;
import generated.se.sundsvall.lifecareintegrator.CalculationExpense;
import generated.se.sundsvall.lifecareintegrator.CalculationIncome;
import generated.se.sundsvall.lifecareintegrator.CalculationPerson;
import generated.se.sundsvall.lifecareintegrator.Decision;
import generated.se.sundsvall.lifecareintegrator.DocumentMetadata;
import generated.se.sundsvall.lifecareintegrator.FamilyCareDecisionDetails;
import generated.se.sundsvall.lifecareintegrator.Payment;
import generated.se.sundsvall.lifecareintegrator.RelatedPerson;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;

import static java.time.Month.JANUARY;
import static java.time.Month.JUNE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LifecareCaseHistoryServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String ERRAND_ID = "b82bd8ac-1507-4d9a-958d-369261eecc15";

	private static final String PERSON_ID = "199001011234";
	private static final LocalDate FROM = LocalDate.of(2026, JANUARY, 1);
	private static final LocalDate TO = LocalDate.of(2026, JUNE, 30);

	@Mock
	private LifecareIntegratorIntegration lifecareIntegratorIntegrationMock;

	@InjectMocks
	private LifecareCaseHistoryService service;

	@Test
	void listCalculationsMapsHeaderAndRows() {
		final var dto = new Calculation()
			.id(7001).norm("Riksnorm 2026").fromDate(LocalDate.parse("2026-06-01")).toDate(LocalDate.parse("2026-06-30"))
			.incomeSum(BigDecimal.valueOf(12000.0)).expenseSum(BigDecimal.valueOf(9500.0)).specialExpenseSum(BigDecimal.valueOf(500.0)).normSum(BigDecimal.valueOf(10500.0))
			.commonHouseholdCost(BigDecimal.valueOf(1200.0)).familyCost(BigDecimal.valueOf(800.0)).balance(BigDecimal.valueOf(-2000.0)).totalSum(BigDecimal.valueOf(8500.0)).finalCalculation(true)
			.addPersonsItem(new CalculationPerson().partyId("200001011234").name("Barn").amount(BigDecimal.valueOf(4500.0)).deviationFromDate(LocalDate.parse("2026-06-01")).deviationToDate(LocalDate.parse("2026-06-30")))
			.addIncomesItem(new CalculationIncome().type("Lön").amountApplicant(BigDecimal.valueOf(12000.0)).applicantSearchDate(LocalDate.parse("2026-05-15")).amountCoApplicant(BigDecimal.valueOf(0.0)).coApplicantSearchDate(null))
			.addExpensesItem(new CalculationExpense().type("Hyra").appliedAmount(BigDecimal.valueOf(7500.0)).approvedAmount(BigDecimal.valueOf(7000.0)))
			.addSpecialExpensesItem(new CalculationExpense().type("Tandvård").appliedAmount(BigDecimal.valueOf(500.0)).approvedAmount(BigDecimal.valueOf(500.0)));
		when(lifecareIntegratorIntegrationMock.getCalculations(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(List.of(dto));

		final var result = service.listCalculations(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, FROM, TO);

		assertThat(result).singleElement().satisfies(calculation -> {
			assertThat(calculation.id()).isEqualTo(7001);
			assertThat(calculation.norm()).isEqualTo("Riksnorm 2026");
			assertThat(calculation.normSum()).isEqualTo(BigDecimal.valueOf(10500.0));
			assertThat(calculation.isFinal()).isTrue();
			// The personnummer FamilyCare returned is not passed on: the history names the person only.
			assertThat(calculation.persons()).singleElement().satisfies(person -> assertThat(person).hasToString(
				"CalculationPersonView[name=Barn, amount=4500.0, deviationFromDate=2026-06-01, deviationToDate=2026-06-30]"));
			assertThat(calculation.incomes()).singleElement().satisfies(income -> assertThat(income.type()).isEqualTo("Lön"));
			assertThat(calculation.expenses()).singleElement().satisfies(expense -> assertThat(expense.approvedAmount()).isEqualTo(BigDecimal.valueOf(7000.0)));
			assertThat(calculation.specialExpenses()).singleElement().satisfies(expense -> assertThat(expense.type()).isEqualTo("Tandvård"));
		});
	}

	@Test
	void listDecisionsMapsHeaderAndPersons() {
		final var dto = new Decision()
			.source(Decision.SourceEnum.FAMILY_CARE)
			.decisionId("9900").decided(LocalDate.parse("2026-06-02")).type("Bifall").validFrom(LocalDate.parse("2026-06-01")).validTo(LocalDate.parse("2026-06-30"))
			.reason("Beviljas").decisionMaker("Anna").amount(BigDecimal.valueOf(8500.0))
			.familyCareDetails(new FamilyCareDecisionDetails()
				.organization("IFO").serviceId(2).coApplicant("198001019999").reasonCoApplicant("Sammanboende")
				.addPersonsItem(new RelatedPerson().partyId("198001019999").name("Sven").coApplicant(true)));
		when(lifecareIntegratorIntegrationMock.getDecisions(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(List.of(dto));

		assertThat(service.listDecisions(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, FROM, TO)).singleElement().satisfies(decision -> {
			assertThat(decision.id()).isEqualTo(9900);
			assertThat(decision.type()).isEqualTo("Bifall");
			assertThat(decision.serviceId()).isEqualTo(2);
			assertThat(decision.amount()).isEqualTo(BigDecimal.valueOf(8500.0));
			assertThat(decision.persons()).singleElement().satisfies(person -> assertThat(person.coApplicant()).isTrue());
		});
	}

	@Test
	void listDocumentsMapsMetadata() {
		final var dto = new DocumentMetadata().id("doc-1").title("Beslut").date(LocalDate.parse("2026-06-02")).documentType("Beslut").ownerType("Decision");
		when(lifecareIntegratorIntegrationMock.getDocuments(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(List.of(dto));

		assertThat(service.listDocuments(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, FROM, TO)).singleElement().satisfies(document -> {
			assertThat(document.id()).isEqualTo("doc-1");
			assertThat(document.title()).isEqualTo("Beslut");
			assertThat(document.documentType()).isEqualTo("Beslut");
		});
	}

	@Test
	void listPaymentsMapsHeaderAndPayeeButNotPersons() {
		final var dto = new Payment()
			.id(4711).amount(BigDecimal.valueOf(8500.0)).paymentMethod("Bankkonto").payDate(LocalDate.parse("2026-05-27")).clearing("1234").accountNumber("5678901")
			.name("Anna Andersson").streetAddress("Storgatan 1").careOfAddress("c/o Test").postalCode("85230").postalAddress("Sundsvall")
			.message("Ekonomiskt bistånd").concernedMonth("2026-06")
			.addPersonsItem(new RelatedPerson().partyId("198001019999").name("Sven"));
		when(lifecareIntegratorIntegrationMock.getPayments(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(List.of(dto));

		assertThat(service.listPayments(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, FROM, TO)).singleElement().satisfies(payment -> {
			assertThat(payment.id()).isEqualTo(4711);
			assertThat(payment.amount()).isEqualTo(BigDecimal.valueOf(8500.0));
			assertThat(payment.paymentMethod()).isEqualTo("Bankkonto");
			assertThat(payment.payDate()).isEqualTo("2026-05-27");
			assertThat(payment.clearing()).isEqualTo("1234");
			assertThat(payment.accountNumber()).isEqualTo("5678901");
			assertThat(payment.name()).isEqualTo("Anna Andersson");
			assertThat(payment.streetAddress()).isEqualTo("Storgatan 1");
			assertThat(payment.careOfAddress()).isEqualTo("c/o Test");
			assertThat(payment.postalCode()).isEqualTo("85230");
			assertThat(payment.postalAddress()).isEqualTo("Sundsvall");
			assertThat(payment.message()).isEqualTo("Ekonomiskt bistånd");
			assertThat(payment.concernedMonth()).isEqualTo("2026-06");
			assertThat(payment.toString()).doesNotContain("198001019999");
		});
	}

	@Test
	void documentContentForwards() {
		when(lifecareIntegratorIntegrationMock.getDocumentContent(MUNICIPALITY_ID, ERRAND_ID, "party-1", "doc-1")).thenReturn("%PDF-1.4".getBytes());

		assertThat(service.documentContent(MUNICIPALITY_ID, ERRAND_ID, "party-1", "doc-1")).isEqualTo("%PDF-1.4".getBytes());
		verify(lifecareIntegratorIntegrationMock).getDocumentContent(MUNICIPALITY_ID, ERRAND_ID, "party-1", "doc-1");
	}
}
