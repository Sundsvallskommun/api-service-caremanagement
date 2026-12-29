package se.sundsvall.caremanagement.lifecare.service.mapper;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;

class IncomeTypeMapperTest {

	@ParameterizedTest
	@MethodSource("incomeTypeArguments")
	void incomeTypeForFamilyCareName(final String familyCareName, final String expected) {
		final var result = IncomeTypeMapper.incomeTypeForFamilyCareName(familyCareName);

		if (expected == null) {
			assertThat(result).isEmpty();
		} else {
			assertThat(result).contains(expected);
		}
	}

	private static Stream<Arguments> incomeTypeArguments() {
		return Stream.of(
			Arguments.of(null, null),
			Arguments.of("", null),
			Arguments.of("   ", null),
			Arguments.of("Lön efter skatt", "SALARY"),
			Arguments.of("  LÖN EFTER SKATT  ", "SALARY"),
			Arguments.of("Pension/SA/Livränta/Omvårdnadsbidrag", "OCCUPATIONAL_PENSION_INSURANCE"),
			Arguments.of("Underhållsstöd", "CHILD_SUPPORT"),
			Arguments.of("Swish/Insättningar/Överföringar", "SWISH_DEPOSITS"),
			Arguments.of("Övriga inkomster", null),
			Arguments.of("PLV", null),
			Arguments.of("Tjänstepension", null),
			Arguments.of("Underhållsbidrag från den andra föräldern", null),
			Arguments.of("Hyresdel från barn", null),
			Arguments.of("Barnpension", null),
			Arguments.of("Pension", null),
			Arguments.of("Bostadsbidrag", null),
			Arguments.of("Sjukersättning", null),
			Arguments.of("Aktivitetsersättning", null));
	}

	@Test
	void everyUnambiguousForwardNameResolvesBack() {
		final var forward = IncomeTypeMapper.APPLICATION_TYPE_TO_FC_NAME;

		forward.forEach((incomeType, familyCareName) -> {
			final var sharedName = forward.values().stream().filter(familyCareName::equals).count() > 1;
			if (!sharedName) {
				assertThat(IncomeTypeMapper.incomeTypeForFamilyCareName(familyCareName)).contains(incomeType);
			} else {
				assertThat(IncomeTypeMapper.incomeTypeForFamilyCareName(familyCareName)).isEmpty();
			}
		});
	}
}
