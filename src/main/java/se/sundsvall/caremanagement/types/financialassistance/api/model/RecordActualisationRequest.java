package se.sundsvall.caremanagement.types.financialassistance.api.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.Objects;

@Schema(description = "The Lifecare actualisation pw-drakel created for the errand, to record on it.")
public class RecordActualisationRequest {

	@Schema(description = "The id of the actualisation created in Lifecare", examples = "4711", requiredMode = Schema.RequiredMode.REQUIRED)
	@NotNull
	@Positive
	private Integer actualisationId;

	@Schema(description = "The Lifecare insats the actualisation was linked to. Replaces the errand's lifecareServiceId; when null, the errand's is left as it is", examples = "7700")
	private Integer serviceId;

	@Schema(description = "User id of the caseworker the actualisation was assigned to in Lifecare. When set, the errand is assigned to them", examples = "jane02doe")
	@Size(max = 64)
	private String assignedUserId;

	public static RecordActualisationRequest create() {
		return new RecordActualisationRequest();
	}

	public Integer getActualisationId() {
		return actualisationId;
	}

	public void setActualisationId(final Integer actualisationId) {
		this.actualisationId = actualisationId;
	}

	public RecordActualisationRequest withActualisationId(final Integer actualisationId) {
		this.actualisationId = actualisationId;
		return this;
	}

	public Integer getServiceId() {
		return serviceId;
	}

	public void setServiceId(final Integer serviceId) {
		this.serviceId = serviceId;
	}

	public RecordActualisationRequest withServiceId(final Integer serviceId) {
		this.serviceId = serviceId;
		return this;
	}

	public String getAssignedUserId() {
		return assignedUserId;
	}

	public void setAssignedUserId(final String assignedUserId) {
		this.assignedUserId = assignedUserId;
	}

	public RecordActualisationRequest withAssignedUserId(final String assignedUserId) {
		this.assignedUserId = assignedUserId;
		return this;
	}

	@Override
	public boolean equals(final Object o) {
		if (o == null || getClass() != o.getClass())
			return false;
		final RecordActualisationRequest that = (RecordActualisationRequest) o;
		return Objects.equals(actualisationId, that.actualisationId) && Objects.equals(serviceId, that.serviceId) && Objects.equals(assignedUserId, that.assignedUserId);
	}

	@Override
	public int hashCode() {
		return Objects.hash(actualisationId, serviceId, assignedUserId);
	}

	@Override
	public String toString() {
		return "RecordActualisationRequest{actualisationId=" + actualisationId + ", serviceId=" + serviceId + ", assignedUserId='" + assignedUserId + "'}";
	}
}
