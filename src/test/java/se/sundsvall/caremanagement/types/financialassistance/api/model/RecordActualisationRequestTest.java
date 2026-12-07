package se.sundsvall.caremanagement.types.financialassistance.api.model;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanConstructor;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanEquals;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanHashCode;
import static com.google.code.beanmatchers.BeanMatchers.hasValidBeanToString;
import static com.google.code.beanmatchers.BeanMatchers.hasValidGettersAndSetters;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.CoreMatchers.allOf;

class RecordActualisationRequestTest {

	@Test
	void testBean() {
		MatcherAssert.assertThat(RecordActualisationRequest.class, allOf(
			hasValidBeanConstructor(),
			hasValidGettersAndSetters(),
			hasValidBeanHashCode(),
			hasValidBeanEquals(),
			hasValidBeanToString()));
	}

	@Test
	void testBuilderMethods() {
		final var request = RecordActualisationRequest.create()
			.withActualisationId(4711)
			.withServiceId(7700)
			.withAssignedUserId("jane02doe");

		assertThat(request.getActualisationId()).isEqualTo(4711);
		assertThat(request.getServiceId()).isEqualTo(7700);
		assertThat(request.getAssignedUserId()).isEqualTo("jane02doe");
	}

	@Test
	void testNoDirtOnCreatedBean() {
		assertThat(RecordActualisationRequest.create()).hasAllNullFieldsOrProperties();
	}
}
