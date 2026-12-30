package se.sundsvall.caremanagement.types.financialassistance.service.lifecare;

import generated.se.sundsvall.lifecareintegrator.DecisionReason;
import generated.se.sundsvall.lifecareintegrator.DecisionRequest;
import generated.se.sundsvall.lifecareintegrator.DecisionType;
import generated.se.sundsvall.lifecareintegrator.SavedDecision;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.util.StringUtils;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionReason;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionSaveRequest;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionType;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.LifecareDecisionView;

import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.OUTCOME_AVSLAG;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.OUTCOME_BIFALL;

final class LifecareDecisionMapper {

	/**
	 * Lifecare's decision type categories 0 (approval) and 10 (rejection). Other categories (recovery claim, advance, …)
	 * are refused, since what else they set off in Lifecare is not captured.
	 */
	static final Map<Integer, String> OUTCOME_BY_CATEGORY = Map.of(0, OUTCOME_BIFALL, 10, OUTCOME_AVSLAG);

	private LifecareDecisionMapper() {}

	static Optional<String> outcomeFor(final Integer category) {
		return Optional.ofNullable(category).map(OUTCOME_BY_CATEGORY::get);
	}

	static LifecareDecisionView toView(final SavedDecision saved) {
		return new LifecareDecisionView(
			saved.getId(),
			saved.getDecisionTypeCode(),
			outcomeFor(saved.getCategory()).orElse(null),
			Optional.ofNullable(saved.getDate()).orElse(""),
			toPeriodEnd(saved.getPeriodFrom()),
			toPeriodEnd(saved.getPeriodTo()),
			Optional.ofNullable(saved.getAmount()).orElse(BigDecimal.ZERO),
			toReasonCode(saved.getReasonCode()),
			saved.getReason(),
			saved.getMessage(),
			Boolean.TRUE.equals(saved.getLocked()),
			toReasonCode(saved.getCoApplicantReasonCode()),
			saved.getCoApplicantReason());
	}

	static List<LifecareDecisionType> toTypes(final List<DecisionType> types) {
		return types.stream()
			.map(type -> new LifecareDecisionType(type.getCode(), type.getName(), outcomeFor(type.getCategory()).orElse(null)))
			.toList();
	}

	static List<LifecareDecisionReason> toReasons(final List<DecisionReason> reasons) {
		return reasons.stream()
			.map(reason -> new LifecareDecisionReason(reason.getCode(), reason.getName(), reason.getHeader()))
			.toList();
	}

	static DecisionRequest toDecisionRequest(final LifecareDecisionSaveRequest request) {
		return new DecisionRequest()
			.decisionTypeCode(request.decisionCode())
			.date(request.date())
			.periodFrom(request.periodFrom())
			.periodTo(request.periodTo())
			.amount(request.amount())
			.reasonCode(request.reasonCode())
			.coApplicantReasonCode(request.coApplicantReasonCode())
			.message(request.decisionMessage())
			.writeProtect(Boolean.TRUE.equals(request.writeProtect()));
	}

	/** Lifecare sends an empty string for no date. */
	private static String toPeriodEnd(final String date) {
		return Optional.ofNullable(date).filter(StringUtils::hasText).orElse(null);
	}

	/** Lifecare sends 0 for no reason. */
	private static Integer toReasonCode(final Integer code) {
		return Optional.ofNullable(code).filter(value -> value > 0).orElse(null);
	}
}
