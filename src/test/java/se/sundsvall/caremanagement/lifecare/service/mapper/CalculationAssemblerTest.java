package se.sundsvall.caremanagement.lifecare.service.mapper;

import generated.se.sundsvall.lifecareintegrator.ActualisationReference;
import generated.se.sundsvall.lifecareintegrator.CalculationExpenseRequest;
import generated.se.sundsvall.lifecareintegrator.CalculationIncomeRequest;
import generated.se.sundsvall.lifecareintegrator.CalculationPersonRequest;
import generated.se.sundsvall.lifecareintegrator.CalculationProposal;
import generated.se.sundsvall.lifecareintegrator.Norm;
import generated.se.sundsvall.lifecareintegrator.ProposalCase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Month;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationHeader;
import se.sundsvall.caremanagement.lifecare.service.model.CalculationSections;

import static java.time.Month.JUNE;
import static org.assertj.core.api.Assertions.assertThat;

class CalculationAssemblerTest {

	private static final String PERSON_ID = "198001012389";
	private static final YearMonth MONTH = YearMonth.of(2026, JUNE);

	@Test
	void assemblesPersonDatesAndIncomes() {
		final var income = new CalculationIncomeRequest().typeId(10).applicantAmount(BigDecimal.valueOf(2400));

		final var body = CalculationAssembler.assemble(PERSON_ID, null, List.of(income), MONTH, List.of());

		assertThat(body.getPartyId()).isEqualTo(PERSON_ID);
		assertThat(body.getCalculationDate()).isEqualTo(LocalDate.of(2026, JUNE, 1));
		assertThat(body.getCalculationFromDate()).isEqualTo(LocalDate.of(2026, JUNE, 1));
		assertThat(body.getCalculationToDate()).isEqualTo(LocalDate.of(2026, JUNE, 30));
		assertThat(body.getIncomes()).containsExactly(income);
		assertThat(body.getServiceId()).isNull();
		assertThat(body.getInvestigationId()).isNull();
		assertThat(body.getNormId()).isNull();
		assertThat(body.getActualisationId()).isNull();
	}

	@Test
	void picksFirstServiceInvestigationAndCoveringNorm() {
		final var proposal = new CalculationProposal()
			.addServicesItem(new ProposalCase().id(5))
			.addServicesItem(new ProposalCase().id(6))
			.addInvestigationsItem(new ProposalCase().id(7))
			.addNormsItem(new Norm().id(100).validFrom(LocalDate.of(2020, 1, 1)).validTo(LocalDate.of(2025, 12, 31)))
			.addNormsItem(new Norm().id(200).validFrom(LocalDate.of(2026, 1, 1)).validTo(LocalDate.of(2026, 12, 31)));

		final var body = CalculationAssembler.assemble(PERSON_ID, proposal, List.of(), MONTH, List.of());

		assertThat(body.getServiceId()).isNull();
		assertThat(body.getInvestigationId()).isNull();
		assertThat(body.getNormId()).isEqualTo(200);
	}

	@Test
	void linksTheErrandsInsatsWhenTheProposalOffersItAndNeverAnInvestigation() {
		final var proposal = new CalculationProposal()
			.addServicesItem(new ProposalCase().id(9).type(31).name("Vux"))
			.addServicesItem(new ProposalCase().id(2).type(27).name("Ekonomiskt bistånd"))
			.addInvestigationsItem(new ProposalCase().id(7));
		final var sections = new CalculationSections(List.of(), List.of(), List.of(), List.of(), new CalculationHeader(null, null, null, null, null, null, 2));

		final var body = CalculationAssembler.assemble(PERSON_ID, proposal, sections, MONTH, List.of());

		assertThat(body.getServiceId()).isEqualTo(2);
		assertThat(body.getInvestigationId()).isNull();
	}

	@Test
	void leavesTheCalculationUnlinkedWhenTheProposalDoesNotOfferTheErrandsInsats() {
		final var proposal = new CalculationProposal()
			.addServicesItem(new ProposalCase().id(9).type(31));
		final var withUnofferedInsats = new CalculationSections(List.of(), List.of(), List.of(), List.of(), new CalculationHeader(null, null, null, null, null, null, 2));
		final var withoutInsats = new CalculationSections(List.of(), List.of(), List.of(), List.of(), new CalculationHeader(null, null, null, null, null, null, null));

		assertThat(CalculationAssembler.assemble(PERSON_ID, proposal, withUnofferedInsats, MONTH, List.of()).getServiceId()).isNull();
		assertThat(CalculationAssembler.assemble(PERSON_ID, proposal, withoutInsats, MONTH, List.of()).getServiceId()).isNull();
		assertThat(CalculationAssembler.assemble(PERSON_ID, null, withUnofferedInsats, MONTH, List.of()).getServiceId()).isNull();
	}

	@Test
	void picksTheNormTheApplicationAskedForWhenSeveralCoverTheMonth() {
		final var proposal = new CalculationProposal()
			.addNormsItem(new Norm().id(4).name("Matnorm 2026").validFrom(LocalDate.of(2026, 8, 1)).validTo(LocalDate.of(2027, 2, 28)))
			.addNormsItem(new Norm().id(3).name("Nettonorm 2026").validFrom(LocalDate.of(2026, 8, 1)).validTo(LocalDate.of(2027, 2, 28)))
			.addNormsItem(new Norm().id(1).name("Riksnorm 2026").validFrom(LocalDate.of(2026, 6, 1)).validTo(LocalDate.of(2027, 2, 28)));

		assertThat(CalculationAssembler.selectNormId(proposal, MONTH, List.of("NATIONAL_NORM"))).contains(1);
	}

	@Test
	void fallsBackToTheCoveringNormWhenTheNormTypeNamesNoCatalogueEntry() {
		final var proposal = new CalculationProposal()
			.addNormsItem(new Norm().id(4).name("Matnorm 2026").validFrom(LocalDate.of(2026, 6, 1)).validTo(LocalDate.of(2027, 2, 28)))
			.addNormsItem(new Norm().id(1).name("Riksnorm 2026").validFrom(LocalDate.of(2026, 6, 1)).validTo(LocalDate.of(2027, 2, 28)));

		assertThat(CalculationAssembler.selectNormId(proposal, MONTH, List.of("OTHER_NORM"))).contains(4);
	}

	@Test
	void fallsBackToFirstNormWhenNoneCoversTheMonth() {
		final var proposal = new CalculationProposal()
			.addNormsItem(new Norm().id(100).validFrom(LocalDate.of(2020, 1, 1)).validTo(LocalDate.of(2020, 12, 31)))
			.addNormsItem(new Norm().id(200).validFrom(LocalDate.of(2021, 1, 1)).validTo(LocalDate.of(2021, 12, 31)));

		final var body = CalculationAssembler.assemble(PERSON_ID, proposal, List.of(), MONTH, List.of());

		assertThat(body.getNormId()).isEqualTo(100);
	}

	@Test
	void linksAktualiseringOnlyWhenMandatory() {
		final var mandatory = new CalculationProposal()
			.actualisationMandatory(true)
			.addActualisationsItem(new ActualisationReference().id(42));
		assertThat(CalculationAssembler.assemble(PERSON_ID, mandatory, List.of(), MONTH, List.of()).getActualisationId()).isEqualTo(42);

		final var notMandatory = new CalculationProposal()
			.actualisationMandatory(false)
			.addActualisationsItem(new ActualisationReference().id(42));
		assertThat(CalculationAssembler.assemble(PERSON_ID, notMandatory, List.of(), MONTH, List.of()).getActualisationId()).isNull();
	}

	@Test
	void assemblesAllSectionsAndAppliesHeaderOverrides() {
		final var income = new CalculationIncomeRequest().typeId(10).applicantAmount(BigDecimal.valueOf(2400));
		final var expense = new CalculationExpenseRequest().typeId(20);
		final var specialExpense = new CalculationExpenseRequest().typeId(30);
		final var person = new CalculationPersonRequest().partyId(PERSON_ID);
		final var header = new CalculationHeader(999, LocalDate.of(2026, JUNE, 5), LocalDate.of(2026, JUNE, 25),
			LocalDate.of(2026, JUNE, 5), true, 3, null);

		final var proposal = new CalculationProposal()
			.addNormsItem(new Norm().id(200).validFrom(LocalDate.of(2026, 1, 1)).validTo(LocalDate.of(2026, 12, 31)));

		final var sections = new CalculationSections(List.of(income), List.of(expense), List.of(specialExpense), List.of(person), header);
		final var body = CalculationAssembler.assemble(PERSON_ID, proposal, sections, MONTH, List.of());

		assertThat(body.getPartyId()).isEqualTo(PERSON_ID);
		assertThat(body.getIncomes()).containsExactly(income);
		assertThat(body.getExpenses()).containsExactly(expense);
		assertThat(body.getSpecialExpenses()).containsExactly(specialExpense);
		assertThat(body.getPersons()).containsExactly(person);
		assertThat(body.getNormId()).isEqualTo(999);
		assertThat(body.getCalculationFromDate()).isEqualTo(LocalDate.of(2026, JUNE, 5));
		assertThat(body.getCalculationToDate()).isEqualTo(LocalDate.of(2026, JUNE, 25));
		assertThat(body.getCalculationDate()).isEqualTo(LocalDate.of(2026, JUNE, 5));
		assertThat(body.getHasCustomHouseholdSize()).isTrue();
		assertThat(body.getHouseholdSize()).isEqualTo(3);
	}

	@Test
	void nullSectionFieldsLeaveBodyDefaults() {
		final var proposal = new CalculationProposal()
			.addNormsItem(new Norm().id(200).validFrom(LocalDate.of(2026, 1, 1)).validTo(LocalDate.of(2026, 12, 31)));

		final var sections = new CalculationSections(null, null, null, null, null);
		final var body = CalculationAssembler.assemble(PERSON_ID, proposal, sections, MONTH, List.of());

		assertThat(body.getIncomes()).isEmpty();
		assertThat(body.getExpenses()).isEmpty();
		assertThat(body.getSpecialExpenses()).isEmpty();
		assertThat(body.getPersons()).isEmpty();
		assertThat(body.getNormId()).isEqualTo(200);
		assertThat(body.getCalculationFromDate()).isEqualTo(LocalDate.of(2026, JUNE, 1));
		assertThat(body.getCalculationToDate()).isEqualTo(LocalDate.of(2026, JUNE, 30));
	}

	@Test
	void matchingNormIdIsStrict() {
		final var proposal = new CalculationProposal()
			.addNormsItem(new Norm().id(4).name("Matnorm 2026").validFrom(LocalDate.of(2026, 1, 1)).validTo(LocalDate.of(2026, 12, 31)))
			.addNormsItem(new Norm().id(1).name("Riksnorm 2026").validFrom(LocalDate.of(2026, 1, 1)).validTo(LocalDate.of(2026, 12, 31)))
			.addNormsItem(new Norm().id(9).name("Specnorm 2025").validFrom(LocalDate.of(2025, 1, 1)).validTo(LocalDate.of(2025, 12, 31)));
		final var september = YearMonth.of(2026, Month.SEPTEMBER);

		assertThat(CalculationAssembler.matchingNormId(proposal, september, List.of("riksnorm"))).contains(1);
		assertThat(CalculationAssembler.matchingNormId(proposal, september, List.of("Specnorm"))).isEmpty();
		assertThat(CalculationAssembler.matchingNormId(proposal, september, List.of())).isEmpty();
		assertThat(CalculationAssembler.matchingNormId(proposal, september, null)).isEmpty();
		assertThat(CalculationAssembler.matchingNormId(null, september, List.of("Riksnorm"))).isEmpty();
	}
}
