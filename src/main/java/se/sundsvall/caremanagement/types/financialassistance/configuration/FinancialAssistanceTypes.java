package se.sundsvall.caremanagement.types.financialassistance.configuration;

import java.util.List;
import se.sundsvall.caremanagement.types.financialassistance.api.model.FinancialAssistanceMetadata;
import se.sundsvall.caremanagement.types.financialassistance.api.model.TypeOption;

// Mina sidor hardcodes its own income and cost lists and never reads this catalogue: removing a citizen code here
// makes every application that still ticks it fail with 400 until the frontend changes too.
public final class FinancialAssistanceTypes {

	private FinancialAssistanceTypes() {}

	private static final String GROUP_HOUSING = "HOUSING";
	private static final String GROUP_WORK_AND_STUDIES = "WORK_AND_STUDIES";
	private static final String GROUP_HEALTH = "HEALTH";
	private static final String GROUP_OTHER = "OTHER";

	public static final List<TypeOption> INCOME_TYPES = List.of(
		income("OTHER_INCOME", "Annan inkomst (lån, spelvinst, försörjning av tillgång, gåva, kontanter)", "Övriga inkomster"),
		income("FINANCIAL_AID_OTHER_MUNICIPALITY", "Ekonomiskt bistånd från annan kommun", null),
		income("SALARY", "Lön", "Lön efter skatt"),
		income("SWISH_DEPOSITS", "Swish/kontoinsättningar", "Swish/Insättningar/Överföringar"),
		income("OCCUPATIONAL_PENSION_INSURANCE", "Tjänstepension/försäkringar", null),
		income("CHILD_SUPPORT", "Underhållsbidrag från den andra föräldern", null),
		income("RENT_SHARE_FROM_CHILD", "Hyresdel från barn", null),
		caseworkerOnly("UNEMPLOYMENT_BENEFIT", "A-kassa"),
		caseworkerOnly("UNEMPLOYMENT_OR_ALPHA_BENEFIT", "A-kassa/Alfaersättning"),
		caseworkerOnly("ACTIVITY_COMPENSATION", "Aktivitetsersättning"),
		caseworkerOnly("ACTIVITY_SUPPORT", "Aktivitetsstöd"),
		caseworkerOnly("ALPHA_BENEFIT", "Alfaersättning"),
		caseworkerOnly("CHILD_ALLOWANCE", "Barnbidrag/Flerbarnstillägg"),
		caseworkerOnly("CHILD_PENSION", "Barnpension"),
		caseworkerOnly("HOUSING_ALLOWANCE", "Bostadsbidrag"),
		caseworkerOnly("HOUSING_SUPPLEMENT", "Bostadstillägg"),
		caseworkerOnly("CSN_GRANT", "CSN Bidrag"),
		caseworkerOnly("CSN_LOAN", "CSN Lån"),
		caseworkerOnly("DAILY_ALLOWANCE_FK", "Dagersättning från FK"),
		caseworkerOnly("SURVIVOR_SUPPORT", "Efterlevandestöd"),
		caseworkerOnly("ESTABLISHMENT_BENEFIT", "Etableringsersättning"),
		caseworkerOnly("PARENTAL_BENEFIT", "Föräldrapenning"),
		caseworkerOnly("LODGING_ALLOWANCE", "Inackorderingstillägg"),
		caseworkerOnly("CAPITAL_INCOME", "Inkomst av kapital"),
		caseworkerOnly("PENSION", "Pension"),
		caseworkerOnly("PENSION_ANNUITY_CARE", "Pension/SA/Livränta/Omvårdnadsbidrag"),
		caseworkerOnly("SICKNESS_COMPENSATION", "Sjukersättning"),
		caseworkerOnly("SICKNESS_BENEFIT", "Sjukpenning"),
		caseworkerOnly("TAX_REFUND", "Skatteåterbäring"),
		caseworkerOnly("MAINTENANCE_SUPPORT", "Underhållsstöd"),
		caseworkerOnly("CARE_ALLOWANCE", "Vårdbidrag/Omvårdnadsbidrag"),
		caseworkerOnly("ELDERLY_SUPPORT", "Äldreförsörjningsstöd"),
		caseworkerOnly("SURPLUS_FROM_PREVIOUS_MONTH", "Överskjutande inkomst från föregående månad"));

	public static final List<TypeOption> COST_TYPES = List.of(
		cost("RENT", "Hyra (inte parkering/garage)", "Boendekostnad", GROUP_HOUSING),
		cost("ELECTRICITY", "Elkostnad (totalsumma)", "El 1", GROUP_HOUSING),
		cost("HOME_INSURANCE", "Hemförsäkring (månadskostnad)", "Hemförsäkring", GROUP_HOUSING),
		cost("UNEMPLOYMENT_FUND", "A-kassa", "A-kasseavgift", GROUP_WORK_AND_STUDIES),
		cost("UNION_FEE", "Fackföreningsavgift", "Fackavgift", GROUP_WORK_AND_STUDIES),
		cost("TRAVEL_APPROVED", "Resor till godkänd planering/aktivitet", "Arbetsresor", GROUP_WORK_AND_STUDIES),
		cost("TRAVEL_MEDICAL_TRANSPORT", "Resor med sjukresor/färdtjänst till godkänd planering/aktivitet (egenavgift)", "Sjukresor", GROUP_WORK_AND_STUDIES),
		cost("MEDICAL_CARE", "Läkarvård (inom högkostnadsskydd)", "Läkarvård", GROUP_HEALTH),
		cost("MEDICINE", "Medicin (inom högkostnadsskydd/förmån/egenavgift)", "Medicin", GROUP_HEALTH),
		cost(GROUP_OTHER, "Övrigt bistånd", "Övriga utgifter", GROUP_OTHER),
		caseworkerOnly("ELECTRICITY_2", "El 2"),
		caseworkerOnly("CHILDCARE_FEE", "Barnomsorgsavgift"),
		caseworkerOnly("GLASSES", "Glasögon"),
		caseworkerOnly("VISITATION_COST", "Kostnad i samband med umgänge"),
		caseworkerOnly("DENTAL_CARE", "Tandvård"));

	// Empty on purpose: Lifecare's money type values are not known yet.
	public static final List<TypeOption> MONEY_TYPES = List.of();

	public static final List<TypeOption> PAYMENT_METHODS = List.of(
		caseworkerOnly("BANKGIRO_VIA_PLUSGIRO", "Bankgiro via Plusgiro"),
		caseworkerOnly("BANKKONTO_VIA_PLUSGIRO", "Bankkonto via Plusgiro"),
		caseworkerOnly("MEMORIAL", "Memorial"),
		caseworkerOnly("PERSONKONTO", "Personkonto"),
		caseworkerOnly("PLUSGIRO", "Plusgiro"));

	public static FinancialAssistanceMetadata metadata() {
		return FinancialAssistanceMetadata.create()
			.withIncomeTypes(INCOME_TYPES)
			.withCostTypes(COST_TYPES)
			.withMoneyTypes(MONEY_TYPES)
			.withPaymentMethods(PAYMENT_METHODS);
	}

	private static TypeOption income(final String code, final String externalDisplayName, final String internalDisplayName) {
		return option(code, externalDisplayName, internalDisplayName, null, true);
	}

	private static TypeOption cost(final String code, final String externalDisplayName, final String internalDisplayName, final String group) {
		return option(code, externalDisplayName, internalDisplayName, group, true);
	}

	private static TypeOption caseworkerOnly(final String code, final String internalDisplayName) {
		return option(code, null, internalDisplayName, null, false);
	}

	private static TypeOption option(final String code, final String externalDisplayName, final String internalDisplayName,
		final String group, final boolean citizenReportable) {
		return TypeOption.create()
			.withCode(code)
			.withExternalDisplayName(externalDisplayName)
			.withInternalDisplayName(internalDisplayName)
			.withGroup(group)
			.withCitizenReportable(citizenReportable);
	}
}
