package se.sundsvall.caremanagement.errandtypes.service;

import java.util.List;
import se.sundsvall.caremanagement.errandtypes.api.model.DecisionOption;
import se.sundsvall.caremanagement.errandtypes.api.model.FieldDescriptor;

public interface ErrandTypeSchemaContribution {

	String typeSlug();

	String applicationType();

	List<FieldDescriptor> fields();

	default List<DecisionOption> decisionOptions() {
		return List.of();
	}
}
