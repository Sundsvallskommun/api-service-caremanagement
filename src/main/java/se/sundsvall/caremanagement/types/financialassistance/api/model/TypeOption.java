package se.sundsvall.caremanagement.types.financialassistance.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.Objects;

@Schema(description = "A selectable financial assistance income/cost type — the payload code plus its Mina-sidor + Lifecare labels, form group and citizen flag.")
public class TypeOption {

	@Schema(description = "The type code, as stored on the payload (incomeType / costType)", examples = "RENT")
	private String code;

	@Schema(description = "The citizen Mina-sidor label; null for caseworker-only types not on the citizen form", examples = "Hyra (inte parkering/garage)")
	private String externalDisplayName;

	@Schema(description = "The matching Lifecare caseworker dropdown label, or null when there is no Lifecare counterpart", examples = "Boendekostnad")
	private String internalDisplayName;

	@Schema(description = "Stable code for the Mina-sidor form section the type is shown under; null for income", examples = "HOUSING", allowableValues = {
		"HOUSING", "WORK_AND_STUDIES", "HEALTH", "OTHER"
	})
	private String group;

	@Schema(description = "Whether an applicant may report the type, i.e. whether the code is accepted on the citizen payload. It does "
		+ "not control what the Mina sidor form shows.", examples = "true")
	private boolean citizenReportable;

	public static TypeOption create() {
		return new TypeOption();
	}

	public String getCode() {
		return code;
	}

	public void setCode(final String code) {
		this.code = code;
	}

	public TypeOption withCode(final String code) {
		this.code = code;
		return this;
	}

	public String getExternalDisplayName() {
		return externalDisplayName;
	}

	public void setExternalDisplayName(final String externalDisplayName) {
		this.externalDisplayName = externalDisplayName;
	}

	public TypeOption withExternalDisplayName(final String externalDisplayName) {
		this.externalDisplayName = externalDisplayName;
		return this;
	}

	public String getInternalDisplayName() {
		return internalDisplayName;
	}

	public void setInternalDisplayName(final String internalDisplayName) {
		this.internalDisplayName = internalDisplayName;
	}

	public TypeOption withInternalDisplayName(final String internalDisplayName) {
		this.internalDisplayName = internalDisplayName;
		return this;
	}

	public String getGroup() {
		return group;
	}

	public void setGroup(final String group) {
		this.group = group;
	}

	public TypeOption withGroup(final String group) {
		this.group = group;
		return this;
	}

	public boolean isCitizenReportable() {
		return citizenReportable;
	}

	public void setCitizenReportable(final boolean citizenReportable) {
		this.citizenReportable = citizenReportable;
	}

	public TypeOption withCitizenReportable(final boolean citizenReportable) {
		this.citizenReportable = citizenReportable;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (o == null || getClass() != o.getClass())
			return false;
		final TypeOption that = (TypeOption) o;
		return citizenReportable == that.citizenReportable && Objects.equals(code, that.code)
			&& Objects.equals(externalDisplayName, that.externalDisplayName) && Objects.equals(internalDisplayName, that.internalDisplayName)
			&& Objects.equals(group, that.group);
	}

	@Override
	public int hashCode() {
		return Objects.hash(code, externalDisplayName, internalDisplayName, group, citizenReportable);
	}

	@Override
	public String toString() {
		return "TypeOption{code='" + code + "', externalDisplayName='" + externalDisplayName + "', internalDisplayName='"
			+ internalDisplayName + "', group='" + group + "', citizenReportable=" + citizenReportable + "}";
	}
}
