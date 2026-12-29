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

/**
 * lifecare-integrator's beslut as careM serves them, and careM's outcome for a Lifecare beslutstyp.
 */
final class LifecareDecisionMapper {

	/**
	 * careM's outcome for each Lifecare beslutstyp category careM registers. Every bifall type (category 0) and every
	 * avslag type (category 10) the insats offers can be saved. Other categories (återkrav, förskott and so on) are
	 * listed but refused, since what else they set in motion in Lifecare is not captured.
	 *
	 * <p>
	 * Known limitation: Lifecare's beslutstyper are not fully configured for ekonomiskt bistånd yet, so this mapping
	 * and the set of categories careM lets through are deliberately conservative until that configuration lands.
	 * </p>
	 */
	static final Map<Integer, String> OUTCOME_BY_CATEGORY = Map.of(0, OUTCOME_BIFALL, 10, OUTCOME_AVSLAG);

	private LifecareDecisionMapper() {}

	/**
	 * careM's outcome for a Lifecare beslutstyp category.
	 *
	 * @param  category the category
	 * @return          the outcome, empty for a category careM does not register
	 */
	static Optional<String> outcomeFor(final Integer category) {
		return Optional.ofNullable(category).map(OUTCOME_BY_CATEGORY::get);
	}

	/**
	 * The registered beslut, for the Beslut tab and finalize.
	 *
	 * @param  saved the beslut as the integrator returns it
	 * @return       the view
	 */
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

	/**
	 * The beslutstyper the insats offers, in Lifecare's order.
	 *
	 * @param  types the integrator's beslutstyper
	 * @return       the beslutstyper
	 */
	static List<LifecareDecisionType> toTypes(final List<DecisionType> types) {
		return types.stream()
			.map(type -> new LifecareDecisionType(type.getCode(), type.getName(), outcomeFor(type.getCategory()).orElse(null)))
			.toList();
	}

	/**
	 * The orsaker a beslut of the beslutstyp can carry, each with the heading it sits under.
	 *
	 * @param  reasons the integrator's orsaker
	 * @return         the orsaker
	 */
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

	/** Lifecare sends 0 for no orsak. */
	private static Integer toReasonCode(final Integer code) {
		return Optional.ofNullable(code).filter(value -> value > 0).orElse(null);
	}
}
