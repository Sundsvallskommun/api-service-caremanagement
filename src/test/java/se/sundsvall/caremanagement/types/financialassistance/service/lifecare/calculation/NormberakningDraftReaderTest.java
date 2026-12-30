package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.citizen.service.CitizenService;
import se.sundsvall.caremanagement.types.financialassistance.api.model.CalculationDraft;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormPersonRow;
import se.sundsvall.caremanagement.types.financialassistance.service.FinancialAssistanceCalculationService;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareErrand;
import se.sundsvall.dept44.problem.Problem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@ExtendWith(MockitoExtension.class)
class NormberakningDraftReaderTest {

	private static final LifecareErrand ERRAND = new LifecareErrand("2281", "FINANCIAL_ASSISTANCE", "e1", 1, null, null, null, 2026, 9);

	@Mock
	private FinancialAssistanceCalculationService calculationService;
	@Mock
	private CitizenService citizenService;

	@InjectMocks
	private NormberakningDraftReader reader;

	@Test
	void readsTheDraft() {
		final var draft = CalculationDraft.create();
		when(calculationService.getDraft("2281", "FINANCIAL_ASSISTANCE", "e1")).thenReturn(draft);

		assertThat(reader.read(ERRAND)).isSameAs(draft);
	}

	@Test
	void findsTheDraftBestEffort() {
		final var draft = CalculationDraft.create();
		when(calculationService.getDraft("2281", "FINANCIAL_ASSISTANCE", "e1"))
			.thenReturn(draft)
			.thenThrow(Problem.valueOf(NOT_FOUND, "No draft"));

		assertThat(reader.find(ERRAND)).containsSame(draft);
		assertThat(reader.find(ERRAND)).isEmpty();
	}

	@Test
	void resolvesThePersonnummerItCanOncePerPerson() {
		when(citizenService.getPersonalNumber("2281", "p1")).thenReturn(Optional.of("19880209T050"));
		when(citizenService.getPersonalNumber("2281", "p2")).thenReturn(Optional.empty());
		when(citizenService.getPersonalNumber("2281", "p3")).thenThrow(new IllegalStateException("citizen down"));

		assertThat(reader.personalNumbers("2281", Arrays.asList("p1", "p2", "p3", null, "p1"))).containsExactly(entry("p1", "19880209T050"));
		verify(citizenService, times(1)).getPersonalNumber("2281", "p1");
	}

	@Test
	void resolvesTheDraftPersonsPersonnummer() {
		when(citizenService.getPersonalNumber("2281", "p1")).thenReturn(Optional.of("19880209T050"));
		final var draft = CalculationDraft.create().withPersons(List.of(NormPersonRow.create().withPartyId("p1"), NormPersonRow.create()));

		assertThat(reader.personalNumbersOf(ERRAND, draft)).containsExactly(entry("p1", "19880209T050"));
		assertThat(reader.personalNumbersOf(ERRAND, CalculationDraft.create().withPersons(null))).isEmpty();
	}
}
