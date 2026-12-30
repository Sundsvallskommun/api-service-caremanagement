package se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation;

import generated.se.sundsvall.lifecareintegrator.NormCalculationCatalogue;
import generated.se.sundsvall.lifecareintegrator.NormCalculationCatalogueEntry;
import generated.se.sundsvall.lifecareintegrator.NormCalculationChange;
import generated.se.sundsvall.lifecareintegrator.NormCalculationMember;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import se.sundsvall.caremanagement.lifecare.integration.integrator.LifecareIntegratorIntegration;
import se.sundsvall.caremanagement.types.financialassistance.api.model.NormHeaderInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningDraft;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningRowInput;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningTypeOption;
import se.sundsvall.caremanagement.types.financialassistance.api.model.lifecare.NormberakningTypes;
import se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceTypes;
import se.sundsvall.caremanagement.types.financialassistance.service.FinancialAssistanceCalculationService;
import se.sundsvall.caremanagement.types.financialassistance.service.FinancialAssistanceDraftRowService;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareErrand;
import se.sundsvall.caremanagement.types.financialassistance.service.lifecare.LifecareErrandService;
import se.sundsvall.dept44.problem.Problem;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.UNPROCESSABLE_CONTENT;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormCalculationRequestMapper.toExpenseAddition;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormCalculationRequestMapper.toExpenseChange;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormCalculationRequestMapper.toExpenseRemoval;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormCalculationRequestMapper.toHeaderChange;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormCalculationRequestMapper.toIncomeAddition;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormCalculationRequestMapper.toIncomeChange;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormCalculationRequestMapper.toIncomeRemoval;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormCalculationRequestMapper.toMemberChange;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormberakningMapper.toCaremDraftView;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormberakningMapper.toExpenseInput;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormberakningMapper.toIncomeInput;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormberakningMapper.toLifecareDraftView;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormberakningMapper.toPersonInput;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormberakningMapper.toTypeOptions;
import static se.sundsvall.caremanagement.types.financialassistance.service.lifecare.calculation.NormberakningMapper.toTypes;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

@Service
public class ErrandNormberakningService {

	public static final String PERSONS = "persons";
	public static final String INCOMES = "incomes";
	public static final String EXPENSES = "expenses";

	private static final Logger LOG = LoggerFactory.getLogger(ErrandNormberakningService.class);
	private static final String HOUSING_GROUP = "HOUSING";

	private final LifecareErrandService errandService;
	private final LifecareIntegratorIntegration lifecareIntegratorIntegration;
	private final NormberakningDraftReader draftReader;
	private final FinancialAssistanceCalculationService calculationService;
	private final FinancialAssistanceDraftRowService draftRowService;

	ErrandNormberakningService(final LifecareErrandService errandService, final LifecareIntegratorIntegration lifecareIntegratorIntegration, final NormberakningDraftReader draftReader,
		final FinancialAssistanceCalculationService calculationService, final FinancialAssistanceDraftRowService draftRowService) {
		this.errandService = errandService;
		this.lifecareIntegratorIntegration = lifecareIntegratorIntegration;
		this.draftReader = draftReader;
		this.calculationService = calculationService;
		this.draftRowService = draftRowService;
	}

	public NormberakningDraft readDraft(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		if (errand.calculation().isPresent()) {
			final var calculation = lifecareIntegratorIntegration.readNormCalculation(municipalityId, errand.errandId(), errand.calculation().get());
			final var partyIds = Optional.ofNullable(calculation.getMembers()).orElse(List.of()).stream().map(NormCalculationMember::getPartyId).toList();
			return toLifecareDraftView(calculation, errand.applicationMonth().orElse(null), draftReader.personalNumbers(municipalityId, partyIds));
		}
		final var draft = draftReader.read(errand);
		return toCaremDraftView(draft, draftReader.personalNumbersOf(errand, draft));
	}

	public NormberakningTypes types(final String municipalityId, final String namespace, final String errandId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		if (errand.calculation().isPresent()) {
			return toTypes(catalogueOf(errand));
		}
		// Lifecare splits costs into housing costs (careM's HOUSING group) and other living costs.
		return NormberakningTypes.create()
			.withNorms(lifecareNorms(errand))
			.withIncomeTypes(FinancialAssistanceTypes.INCOME_TYPES.stream().map(NormberakningMapper::toTypeOption).toList())
			.withCostTypes(FinancialAssistanceTypes.COST_TYPES.stream().filter(type -> HOUSING_GROUP.equals(type.getGroup())).map(NormberakningMapper::toTypeOption).toList())
			.withLivingCostTypes(FinancialAssistanceTypes.COST_TYPES.stream().filter(type -> !HOUSING_GROUP.equals(type.getGroup())).map(NormberakningMapper::toTypeOption).toList());
	}

	public void updateHeader(final String municipalityId, final String namespace, final String errandId, final NormHeaderInput input) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		if (errand.calculation().isPresent()) {
			changeInLifecare(errand, toHeaderChange(input));
			return;
		}
		calculationService.patchDraftHeader(municipalityId, namespace, errandId, input);
	}

	public void addRow(final String municipalityId, final String namespace, final String errandId, final String section, final NormberakningRowInput input) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		if (errand.calculation().isPresent()) {
			final var change = switch (section) {
				case INCOMES -> toIncomeAddition(incomeTypeNameOf(errand, input), input);
				case EXPENSES -> toExpenseAddition(input);
				case PERSONS -> throw Problem.valueOf(UNPROCESSABLE_CONTENT, "Personer läggs till i hushållet i Lifecare.");
				default -> throw unknownSection(section);
			};
			changeInLifecare(errand, change);
			return;
		}
		switch (section) {
			case INCOMES -> draftRowService.addDraftIncome(municipalityId, namespace, errandId, toIncomeInput(input));
			case EXPENSES -> draftRowService.addDraftExpense(municipalityId, namespace, errandId, toExpenseInput(input));
			case PERSONS -> draftRowService.addDraftPerson(municipalityId, namespace, errandId, toPersonInput(input));
			default -> throw unknownSection(section);
		}
	}

	public void updateRow(final String municipalityId, final String namespace, final String errandId, final String section, final String rowId, final NormberakningRowInput input) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		if (errand.calculation().isPresent()) {
			final var change = switch (section) {
				case INCOMES -> toIncomeChange(rowId, input);
				case EXPENSES -> toExpenseChange(rowId, input);
				case PERSONS -> toMemberChange(rowId, input);
				default -> throw unknownSection(section);
			};
			changeInLifecare(errand, change);
			return;
		}
		switch (section) {
			case INCOMES -> draftRowService.patchDraftIncome(municipalityId, namespace, errandId, rowId, toIncomeInput(input));
			case EXPENSES -> draftRowService.patchDraftExpense(municipalityId, namespace, errandId, rowId, toExpenseInput(input));
			case PERSONS -> draftRowService.patchDraftPerson(municipalityId, namespace, errandId, rowId, toPersonInput(input));
			default -> throw unknownSection(section);
		}
	}

	public void deleteRow(final String municipalityId, final String namespace, final String errandId, final String section, final String rowId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		if (errand.calculation().isPresent()) {
			final var change = switch (section) {
				case INCOMES -> toIncomeRemoval(rowId);
				case EXPENSES -> toExpenseRemoval(rowId);
				case PERSONS -> throw Problem.valueOf(UNPROCESSABLE_CONTENT, "Personer tas inte bort ur normberäkningen från Drakel.");
				default -> throw unknownSection(section);
			};
			changeInLifecare(errand, change);
			return;
		}
		setDeleted(municipalityId, namespace, errandId, section, rowId, true);
	}

	public void restoreRow(final String municipalityId, final String namespace, final String errandId, final String section, final String rowId) {
		final var errand = errandService.load(municipalityId, namespace, errandId);
		if (errand.calculation().isPresent()) {
			throw Problem.valueOf(UNPROCESSABLE_CONTENT, "En borttagen rad går inte att ändra från Drakel när normberäkningen är sparad i Lifecare. Gör det i Lifecare.");
		}
		setDeleted(municipalityId, namespace, errandId, section, rowId, false);
	}

	private void setDeleted(final String municipalityId, final String namespace, final String errandId, final String section, final String rowId, final boolean deleted) {
		switch (section) {
			case INCOMES -> draftRowService.setDraftIncomeDeleted(municipalityId, namespace, errandId, rowId, deleted);
			case EXPENSES -> draftRowService.setDraftExpenseDeleted(municipalityId, namespace, errandId, rowId, deleted);
			case PERSONS -> draftRowService.setDraftPersonDeleted(municipalityId, namespace, errandId, rowId, deleted);
			default -> throw unknownSection(section);
		}
	}

	private void changeInLifecare(final LifecareErrand errand, final NormCalculationChange change) {
		lifecareIntegratorIntegration.changeNormCalculation(errand.municipalityId(), errand.errandId(), errand.calculationId(), change);
	}

	private NormCalculationCatalogue catalogueOf(final LifecareErrand errand) {
		return Optional.ofNullable(lifecareIntegratorIntegration.readNormCalculation(errand.municipalityId(), errand.errandId(), errand.calculationId()).getCatalogue())
			.orElseGet(NormCalculationCatalogue::new);
	}

	private String incomeTypeNameOf(final LifecareErrand errand, final NormberakningRowInput input) {
		if (input.getTypeName() != null) {
			return input.getTypeName();
		}
		return Optional.ofNullable(catalogueOf(errand).getIncomeTypes()).orElse(List.of()).stream()
			.filter(type -> input.getTypeId() != null && input.getTypeId().equals(type.getId()))
			.map(NormCalculationCatalogueEntry::getName)
			.findFirst()
			.orElseThrow(() -> Problem.valueOf(UNPROCESSABLE_CONTENT, "Lifecare har ingen inkomsttyp \"%s\".".formatted(input.getTypeId())));
	}

	/** Best-effort: without Lifecare's norms only the norm cannot be changed. */
	private List<NormberakningTypeOption> lifecareNorms(final LifecareErrand errand) {
		if (errand.serviceId() == null) {
			return List.of();
		}
		try {
			return toTypeOptions(lifecareIntegratorIntegration.readNormCalculationCatalogue(errand.municipalityId(), errand.errandId(), errand.serviceId()).getNorms());
		} catch (final RuntimeException e) {
			LOG.info("No Lifecare norms for errand {} ({})", sanitizeForLogging(errand.errandId()), e.getClass().getSimpleName());
			return List.of();
		}
	}

	private static RuntimeException unknownSection(final String section) {
		return Problem.valueOf(BAD_REQUEST, "Unknown normberäkning section: %s".formatted(section));
	}
}
