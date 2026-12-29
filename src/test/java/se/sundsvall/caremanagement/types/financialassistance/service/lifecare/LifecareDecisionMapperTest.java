package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.DecisionReason;
import generated.se.sundsvall.lifecareintegrator.DecisionType;
import generated.se.sundsvall.lifecareintegrator.SavedDecision;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionReason;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionSaveRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionType;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionView;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareDecisionMapper.outcomeFor;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareDecisionMapper.toDecisionRequest;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareDecisionMapper.toReasons;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareDecisionMapper.toTypes;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareDecisionMapper.toView;

class LifecareDecisionMapperTest {

	@Test
	void showsTheSavedBeslutAsLifecareHasIt() {
		final var saved = new SavedDecision().id(98).decisionTypeCode(153).category(0).date("2026-09-23").periodFrom("2026-09-01").periodTo("2026-09-30")
			.amount(new BigDecimal("3000")).reasonCode(19).reason("Arbetar deltid").coApplicantReasonCode(4).coApplicantReason("Sjuk")
			.message("<p>Beslut</p>").locked(true);

		assertThat(toView(saved)).isEqualTo(new LifecareDecisionView(98, 153, "BIFALL", "2026-09-23", "2026-09-01", "2026-09-30", new BigDecimal("3000"), 19,
			"Arbetar deltid", "<p>Beslut</p>", true, 4, "Sjuk"));
	}

	@Test
	void readsLifecaresEmptyValuesAsAbsent() {
		final var view = toView(new SavedDecision().id(98).category(9).periodFrom("").reasonCode(0).coApplicantReasonCode(0));

		assertThat(view.outcome()).isNull();
		assertThat(view.date()).isEmpty();
		assertThat(view.periodFrom()).isNull();
		assertThat(view.periodTo()).isNull();
		assertThat(view.amount()).isEqualByComparingTo(BigDecimal.ZERO);
		assertThat(view.reasonCode()).isNull();
		assertThat(view.coApplicantReasonCode()).isNull();
		assertThat(view.locked()).isFalse();
	}

	@Test
	void mapsTheCategoriesCaremRegisters() {
		assertThat(outcomeFor(0)).contains("BIFALL");
		assertThat(outcomeFor(10)).contains("AVSLAG");
		assertThat(outcomeFor(9)).isEmpty();
		assertThat(outcomeFor(null)).isEmpty();
	}

	@Test
	void listsTheBeslutstyperMarkingTheOnesCaremRegisters() {
		final var types = List.of(new DecisionType().code(153).name("Bifall").category(0), new DecisionType().code(161).name("Återkrav").category(9));

		assertThat(toTypes(types)).containsExactly(new LifecareDecisionType(153, "Bifall", "BIFALL"), new LifecareDecisionType(161, "Återkrav", null));
	}

	@Test
	void listsTheOrsakerUnderTheHeadingEachSitsIn() {
		final var reasons = List.of(new DecisionReason().code(19).name("Otillräcklig inkomst").header("Arbetar deltid"));

		assertThat(toReasons(reasons)).containsExactly(new LifecareDecisionReason(19, "Otillräcklig inkomst", "Arbetar deltid"));
	}

	@Test
	void sendsTheCaseworkersBeslut() {
		final var request = new LifecareDecisionSaveRequest(153, LocalDate.of(2026, 9, 23), LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30), new BigDecimal("3000"), 19,
			"<p>Beslut</p>", null, 4);

		final var body = toDecisionRequest(request);

		assertThat(body.getDecisionTypeCode()).isEqualTo(153);
		assertThat(body.getDate()).isEqualTo(LocalDate.of(2026, 9, 23));
		assertThat(body.getPeriodFrom()).isEqualTo(LocalDate.of(2026, 9, 1));
		assertThat(body.getPeriodTo()).isEqualTo(LocalDate.of(2026, 9, 30));
		assertThat(body.getAmount()).isEqualByComparingTo("3000");
		assertThat(body.getReasonCode()).isEqualTo(19);
		assertThat(body.getCoApplicantReasonCode()).isEqualTo(4);
		assertThat(body.getMessage()).isEqualTo("<p>Beslut</p>");
		assertThat(body.getWriteProtect()).isFalse();
	}
}
