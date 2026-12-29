package se.sundsvall.caremanagement.lifecare.service.mapper;

import generated.se.sundsvall.lifecareintegrator.CalculationProposal;
import generated.se.sundsvall.lifecareintegrator.Lookup;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import se.sundsvall.caremanagement.lifecare.service.model.ApplicantRole;
import se.sundsvall.caremanagement.lifecare.service.model.ClassifiedIncome;
import se.sundsvall.caremanagement.lifecare.service.model.FamilyCareIncomeLine;
import se.sundsvall.caremanagement.lifecare.service.model.SsbtekIncome;

import static java.time.Month.MAY;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static se.sundsvall.caremanagement.lifecare.service.model.ApplicantRole.APPLICANT;
import static se.sundsvall.caremanagement.lifecare.service.model.ApplicantRole.CHILD;
import static se.sundsvall.caremanagement.lifecare.service.model.ApplicantRole.CO_APPLICANT;

class ClassifiedIncomeToFamilyCareMapperTest {

	private static CalculationProposal proposal() {
		return new CalculationProposal()
			.addIncomeTypesItem(new Lookup().id(20).name("Bostadsbidrag"))
			.addIncomeTypesItem(new Lookup().id(30).name("Dagersättning"));
	}

	private static ClassifiedIncome classified(final String benefit, final String calculation, final String atgard, final String amount, final ApplicantRole role) {
		return new ClassifiedIncome(new SsbtekIncome(benefit, null, "Månad", new BigDecimal(amount), LocalDate.of(2026, MAY, 15), role), atgard, calculation, false, "note");
	}

	private static ClassifiedIncome fromComparisonPeriod(final String benefit, final String calculation, final String amount) {
		return new ClassifiedIncome(new SsbtekIncome(benefit, null, "Månad", new BigDecimal(amount), LocalDate.of(2026, MAY, 15), APPLICANT),
			"TA_MED", calculation, false, "note", true);
	}

	@Test
	void incomeTypeTotalsSumTheWholeHouseholdPerTypeAndNameTheBenefits() {
		final var totals = ClassifiedIncomeToFamilyCareMapper.toIncomeTypeTotals(List.of(
			classified("Bostadsbidrag", "Bostadsbidrag", "TA_MED", "1000", APPLICANT),
			classified("Bostadsbidrag", "Bostadsbidrag", "TA_MED", "250", CO_APPLICANT),
			classified("Dagersättning", "Dagersättning", "TA_MED", "300", CHILD),
			classified("Aktivitetsstöd", "Dagersättning", "TA_MED", "200", APPLICANT),
			classified("Bostadstillägg", "Bostadsbidrag", "EJ_TA_MED", "999", APPLICANT),
			classified("Studiemedel", "Studiemedel", "TA_MED", "3000", APPLICANT),
			classified("Bostadsbidrag", "Bostadsbidrag", "TA_MED", "50", null)),
			proposal());

		assertThat(totals).extracting(total -> total.typeName(), total -> total.amount().toPlainString(), total -> total.benefits())
			.containsExactly(
				tuple("Bostadsbidrag", "1250", List.of("Bostadsbidrag")),
				tuple("Dagersättning", "500", List.of("Aktivitetsstöd", "Dagersättning")));
	}

	@Test
	void incomeTypeTotalsCountAMissingAmountAsNothing() {
		final var noAmount = new ClassifiedIncome(new SsbtekIncome("Bostadsbidrag", null, "Månad", null, LocalDate.of(2026, MAY, 15), APPLICANT),
			"TA_MED", "Bostadsbidrag", false, "note");

		assertThat(ClassifiedIncomeToFamilyCareMapper.toIncomeTypeTotals(List.of(noAmount), proposal()))
			.singleElement().satisfies(total -> assertThat(total.amount()).isEqualByComparingTo("0"));
		assertThat(ClassifiedIncomeToFamilyCareMapper.toIncomeTypeTotals(null, proposal())).isEmpty();
	}

	@Test
	void dropsAComparisonPeriodIncomeThePreviousMonthAlreadyTransferred() {
		final var kept = ClassifiedIncomeToFamilyCareMapper.withoutAlreadyTransferred(
			List.of(fromComparisonPeriod("Underhållsstöd", "Underhållsstöd", "1673")),
			List.of("Underhållsstöd"));

		assertThat(kept).isEmpty();
	}

	@Test
	void keepsAComparisonPeriodIncomeThePreviousMonthMissed() {
		final var kept = ClassifiedIncomeToFamilyCareMapper.withoutAlreadyTransferred(
			List.of(fromComparisonPeriod("Underhållsstöd", "Underhållsstöd", "1673")),
			List.of("Bostadsbidrag"));

		assertThat(kept).hasSize(1);
	}

	@Test
	void neverDropsAControlPeriodIncomeEvenWhenThePreviousMonthHadTheSameType() {
		final var kept = ClassifiedIncomeToFamilyCareMapper.withoutAlreadyTransferred(
			List.of(classified("Bostadsbidrag", "Bostadsbidrag", "TA_MED_KVITTNING", "1850", APPLICANT)),
			List.of("Bostadsbidrag"));

		assertThat(kept).hasSize(1);
	}

	@Test
	void dropsNothingWhenThePreviousMonthIsUnknown() {
		final var incomes = List.of(fromComparisonPeriod("Underhållsstöd", "Underhållsstöd", "1673"));

		assertThat(ClassifiedIncomeToFamilyCareMapper.withoutAlreadyTransferred(incomes, null)).hasSize(1);
		assertThat(ClassifiedIncomeToFamilyCareMapper.withoutAlreadyTransferred(incomes, List.of())).hasSize(1);
	}

	@Test
	void resolvesCategoryToFamilyCareTypeIdAndSumsPerTypeAndRecipient() {
		final var lines = ClassifiedIncomeToFamilyCareMapper.toIncomeLines(List.of(
			classified("Bostadsbidrag", "Bostadsbidrag", "TA_MED_KVITTNING", "1850", APPLICANT),
			classified("Bostadsbidrag", "Bostadsbidrag", "TA_MED_KVITTNING", "150", APPLICANT),
			classified("Bostadsbidrag", "Bostadsbidrag", "TA_MED_KVITTNING", "200", CO_APPLICANT),
			classified("Dagersättning", "Dagersättning", "TA_MED", "5000", APPLICANT)),
			proposal());

		assertThat(lines)
			.extracting(line -> line.typeId(), line -> line.recipient(), line -> line.amount().intValue())
			.containsExactlyInAnyOrder(
				tuple(20, "APPLICANT", 2000),
				tuple(20, "CO_APPLICANT", 200),
				tuple(30, "APPLICANT", 5000));
	}

	@Test
	void skipsNonTransferableAndUnknownCategory() {
		final var lines = ClassifiedIncomeToFamilyCareMapper.toIncomeLines(List.of(
			classified("Handikappersättning", "-", "EJ_TA_MED", "100", APPLICANT),
			classified("Underhållsstöd", "-", "EJ_PA_LISTAN", "100", APPLICANT),
			classified("Okänd", "Okänd kategori", "TA_MED", "100", APPLICANT),
			classified("Tom", "-", "TA_MED", "100", APPLICANT)),
			proposal());

		assertThat(lines).isEmpty();
	}

	private static CalculationProposal lifecareNamedProposal() {
		return new CalculationProposal()
			.addIncomeTypesItem(new Lookup().id(40).name("Barnbidrag/Flerbarnstillägg"))
			.addIncomeTypesItem(new Lookup().id(41).name("Dagersättning från FK"))
			.addIncomeTypesItem(new Lookup().id(42).name("Pension/SA/Livränta/Omvårdnadsbidrag"))
			.addIncomeTypesItem(new Lookup().id(43).name("A-kassa/Alfaersättning"));
	}

	@ParameterizedTest
	@MethodSource("regelverkCategoryArguments")
	void resolvesARegelverkCategoryToTheLifecareTypeItMeans(final String category, final int expectedTypeId) {
		final var lines = ClassifiedIncomeToFamilyCareMapper.toIncomeLines(
			List.of(classified("Förmån", category, "TA_MED", "1250", APPLICANT)), lifecareNamedProposal());

		assertThat(lines).extracting(FamilyCareIncomeLine::typeId).containsExactly(expectedTypeId);
	}

	private static Stream<Arguments> regelverkCategoryArguments() {
		return Stream.of(
			Arguments.of("Barnbidrag", 40),
			Arguments.of("Dagersättning", 41),
			Arguments.of("PLV", 42),
			Arguments.of(" a-kassa/ALFA ", 43));
	}

	@Test
	void prefersTheCategorysOwnNameWhenLifecareOffersIt() {
		final var lines = ClassifiedIncomeToFamilyCareMapper.toIncomeLines(
			List.of(classified("Dagersättning", "Dagersättning", "TA_MED", "5000", APPLICANT)), proposal());

		assertThat(lines).extracting(FamilyCareIncomeLine::typeId).containsExactly(30);
	}

	@Test
	void dropsAComparisonPeriodIncomeTheLifecareNamedPreviousMonthAlreadyTransferred() {
		final var kept = ClassifiedIncomeToFamilyCareMapper.withoutAlreadyTransferred(
			List.of(fromComparisonPeriod("Allmänt barnbidrag", "Barnbidrag", "1250")),
			List.of("Barnbidrag/Flerbarnstillägg"));

		assertThat(kept).isEmpty();
	}

	@Test
	void untransferableNamesTheTransferableIncomesNoTypeMatches() {
		final var untransferable = ClassifiedIncomeToFamilyCareMapper.untransferable(List.of(
			classified("Allmänt barnbidrag", "Barnbidrag", "TA_MED", "1250", APPLICANT),
			classified("Studiemedel", "Studiemedel", "TA_MED", "3000", CO_APPLICANT),
			classified("Handikappersättning", "-", "EJ_TA_MED", "1450", CO_APPLICANT),
			classified("Okänd", "-", "EJ_PA_LISTAN", "100", APPLICANT)),
			lifecareNamedProposal());

		assertThat(untransferable).extracting(income -> income.income().benefit()).containsExactly("Studiemedel");
	}

	@Test
	void untransferableIsEmptyForNoIncomesAndTreatsAMissingProposalAsNoTypes() {
		assertThat(ClassifiedIncomeToFamilyCareMapper.untransferable(null, lifecareNamedProposal())).isEmpty();
		assertThat(ClassifiedIncomeToFamilyCareMapper.untransferable(
			List.of(classified("Bostadsbidrag", "Bostadsbidrag", "TA_MED_KVITTNING", "1850", APPLICANT)), null))
			.hasSize(1);
	}

	@Test
	void missingPreviousIncomeTypesCountsATranslatedCategoryAsCovered() {
		final var missing = ClassifiedIncomeToFamilyCareMapper.missingPreviousIncomeTypes(
			List.of("Barnbidrag/Flerbarnstillägg", "A-kassa/Alfaersättning"),
			List.of(classified("Allmänt barnbidrag", "Barnbidrag", "TA_MED", "1250", APPLICANT)),
			lifecareNamedProposal());

		assertThat(missing).containsExactly("A-kassa/Alfaersättning");
	}

	@Test
	void missingPreviousIncomeTypesNeverExpectsApplicantReportedIncomesFromSsbtek() {
		final var missing = ClassifiedIncomeToFamilyCareMapper.missingPreviousIncomeTypes(
			List.of("Swish/Insättningar/Överföringar", " lön efter skatt ", "Övriga inkomster",
				"Överskjutande inkomst från föregående månad", "Underhållsstöd"),
			List.of(),
			lifecareNamedProposal());

		assertThat(missing).containsExactly("Underhållsstöd");
	}

	@Test
	void nullClassifiedYieldsEmpty() {
		assertThat(ClassifiedIncomeToFamilyCareMapper.toIncomeLines(null, proposal())).isEmpty();
	}

	@Test
	void toIncomeLinesDropsNullRoleInsteadOfFailing() {
		final var lines = ClassifiedIncomeToFamilyCareMapper.toIncomeLines(List.of(
			classified("Bostadsbidrag", "Bostadsbidrag", "TA_MED_KVITTNING", "1850", APPLICANT),
			classified("Dagersättning", "Dagersättning", "TA_MED", "5000", null)),
			proposal());

		assertThat(lines).extracting(FamilyCareIncomeLine::typeId).containsExactly(20);
	}

	@Test
	void foldsAHouseholdChildsIncomeIntoTheApplicantsColumnAndNamesTheChild() {
		final var child = new SsbtekIncome("Bostadsbidrag", "Barnpension", null, new BigDecimal("300"), LocalDate.parse("2026-09-25"), null, null, null, CHILD, "child-1");
		final var unnamedChild = new SsbtekIncome("Bostadsbidrag", null, null, new BigDecimal("100"), LocalDate.parse("2026-09-10"), null, null, null, CHILD, "child-2");

		final var lines = ClassifiedIncomeToFamilyCareMapper.toIncomeLines(List.of(
			classified("Bostadsbidrag", "Bostadsbidrag", "TA_MED", "1850", APPLICANT),
			new ClassifiedIncome(child, "TA_MED", "Bostadsbidrag", false, "Ta med"),
			new ClassifiedIncome(unnamedChild, "TA_MED", "Bostadsbidrag", false, "Ta med")),
			proposal(), Map.of("child-1", "Kalle"));

		assertThat(lines).singleElement().satisfies(line -> {
			assertThat(line.recipient()).isEqualTo("APPLICANT");
			assertThat(line.amount()).isEqualByComparingTo("2250");
			assertThat(line.date().toLocalDate()).isEqualTo(LocalDate.parse("2026-09-25"));
			assertThat(line.note()).isEqualTo("SSBTEK: Bostadsbidrag / Månad; Bostadsbidrag / Barnpension (barn: Kalle); Bostadsbidrag (barn)");
		});
	}

}
