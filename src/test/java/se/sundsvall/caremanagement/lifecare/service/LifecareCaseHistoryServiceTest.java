package se.sundsvall.caremanagement.lifecare.service;

import generated.se.sundsvall.lifecarefamilycare.ApiPaginationCompositePersonBasedCalculationDTO;
import generated.se.sundsvall.lifecarefamilycare.ApiPaginationCompositePersonBasedDecisionDTO;
import generated.se.sundsvall.lifecarefamilycare.ApiPaginationCompositePersonBasedDocumentDTO;
import generated.se.sundsvall.lifecarefamilycare.ApiPaginationCompositePersonBasedPaymentDTO;
import generated.se.sundsvall.lifecarefamilycare.CommonCalculationExpenseDTO;
import generated.se.sundsvall.lifecarefamilycare.CommonCalculationIncomeDTO;
import generated.se.sundsvall.lifecarefamilycare.CommonCalculationSpecialExpenseDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedCalculationDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedCalculationPersonDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedDecisionDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedDecisionPersonDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedDocumentDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedPaymentDTO;
import generated.se.sundsvall.lifecarefamilycare.PersonBasedPaymentPersonDTO;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.lifecare.integration.LifecareFamilyCare;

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
	private LifecareFamilyCare lifecareFamilyCareIntegrationMock;

	@InjectMocks
	private LifecareCaseHistoryService service;

	@Test
	void listCalculationsMapsHeaderAndRows() {
		final var dto = new PersonBasedCalculationDTO()
			.id(7001).norm("Riksnorm 2026").fromDate("2026-06-01").toDate("2026-06-30")
			.incomeSum(12000.0).expenseSum(9500.0).specialExpenseSum(500.0).normSum(10500.0)
			.commonHouseholdCost(1200.0).familyCost(800.0).balance(-2000.0).totalSum(8500.0)._final(true)
			.addCalculationPersonDTOsItem(new PersonBasedCalculationPersonDTO().personId("200001011234").name("Barn").amount(4500.0).deviationFromDate("2026-06-01").deviationToDate("2026-06-30"))
			.addCalculationIncomesDTOsItem(new CommonCalculationIncomeDTO().type("Lön").amountApplicant(12000.0).applicantSearchDate("2026-05-15").amountCoApplicant(0.0).coApplicantSearchDate(null))
			.addCalculationExpensesDTOsItem(new CommonCalculationExpenseDTO().type("Hyra").appliedAmount(7500.0).approvedAmount(7000.0))
			.addCalculationSpecialExpensesDTOsItem(new CommonCalculationSpecialExpenseDTO().type("Tandvård").appliedAmount(500.0).approvedAmount(500.0));
		when(lifecareFamilyCareIntegrationMock.getCalculations(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().addResultItem(dto));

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
	void listCalculationsEmptyWhenNoPage() {
		when(lifecareFamilyCareIntegrationMock.getCalculations(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-06-30"))).thenReturn(null);

		assertThat(service.listCalculations(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, FROM, TO)).isEmpty();
	}

	@Test
	void listCalculationsHandlesNullRowLists() {
		when(lifecareFamilyCareIntegrationMock.getCalculations(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(new ApiPaginationCompositePersonBasedCalculationDTO().addResultItem(new PersonBasedCalculationDTO().id(1)));

		assertThat(service.listCalculations(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, FROM, TO)).singleElement().satisfies(calculation -> {
			assertThat(calculation.persons()).isEmpty();
			assertThat(calculation.incomes()).isEmpty();
			assertThat(calculation.expenses()).isEmpty();
			assertThat(calculation.specialExpenses()).isEmpty();
		});
	}

	@Test
	void listDecisionsMapsHeaderAndPersons() {
		final var dto = new PersonBasedDecisionDTO()
			.id(9900).date("2026-06-02").type("Bifall").fromDate("2026-06-01").toDate("2026-06-30")
			.reason("Beviljas").decisionMaker("Anna").organization("IFO").serviceId(2).amount(8500.0).coApplicant("198001019999").reasonCoApplicant("Sammanboende")
			.addDecisionPersonDTOsItem(new PersonBasedDecisionPersonDTO().personId("198001019999").name("Sven").isCoApplicant(true));
		when(lifecareFamilyCareIntegrationMock.getDecisions(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(new ApiPaginationCompositePersonBasedDecisionDTO().addResultItem(dto));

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
		final var dto = new PersonBasedDocumentDTO().id("doc-1").title("Beslut").date("2026-06-02").documentType("Beslut").ownerId("9900").ownerType("Decision");
		when(lifecareFamilyCareIntegrationMock.getDocuments(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(new ApiPaginationCompositePersonBasedDocumentDTO().addResultItem(dto));

		assertThat(service.listDocuments(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, FROM, TO)).singleElement().satisfies(document -> {
			assertThat(document.id()).isEqualTo("doc-1");
			assertThat(document.title()).isEqualTo("Beslut");
			assertThat(document.documentType()).isEqualTo("Beslut");
		});
	}

	@Test
	void listPaymentsMapsHeaderAndPayeeButNotPersons() {
		final var dto = new PersonBasedPaymentDTO()
			.id(4711).amount(8500.0).paymentMethod("Bankkonto").payDate("2026-05-27").clearing("1234").accountNumber("5678901")
			.name("Anna Andersson").streetAddress("Storgatan 1").careOfAddress("c/o Test").postalCode("85230").postalAddress("Sundsvall")
			.message("Ekonomiskt bistånd").concernedMonth("2026-06")
			.addPaymentPersonDTOsItem(new PersonBasedPaymentPersonDTO().personId("198001019999").name("Sven"));
		when(lifecareFamilyCareIntegrationMock.getPayments(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, LocalDate.parse("2026-01-01"), LocalDate.parse("2026-06-30")))
			.thenReturn(new ApiPaginationCompositePersonBasedPaymentDTO().addResultItem(dto));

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
	void listPaymentsEmptyWhenLifecareReturnsNothing() {
		when(lifecareFamilyCareIntegrationMock.getPayments(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, FROM, TO)).thenReturn(null);

		assertThat(service.listPayments(MUNICIPALITY_ID, ERRAND_ID, PERSON_ID, FROM, TO)).isEmpty();
	}

	@Test
	void documentContentForwards() {
		when(lifecareFamilyCareIntegrationMock.getDocumentContent(MUNICIPALITY_ID, ERRAND_ID, "doc-1")).thenReturn("%PDF-1.4".getBytes());

		assertThat(service.documentContent(MUNICIPALITY_ID, ERRAND_ID, "doc-1")).isEqualTo("%PDF-1.4".getBytes());
		verify(lifecareFamilyCareIntegrationMock).getDocumentContent(MUNICIPALITY_ID, ERRAND_ID, "doc-1");
	}
}
