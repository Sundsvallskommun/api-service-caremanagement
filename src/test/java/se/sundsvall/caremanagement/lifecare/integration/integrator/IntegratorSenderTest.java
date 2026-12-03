package se.sundsvall.caremanagement.lifecare.integration.integrator;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import se.sundsvall.dept44.support.Identifier;

import static org.assertj.core.api.Assertions.assertThat;

class IntegratorSenderTest {

	@AfterEach
	void removeIdentifier() {
		Identifier.remove();
	}

	@Test
	void sendsCareManagementWhenThereIsNoCaller() {
		assertThat(IntegratorSender.resolveSenderWhenNoCaller()).isEqualTo("caremanagement; type=custom");
	}

	@Test
	void leavesTheCallerToDept44() {
		Identifier.set(Identifier.parse("joe01doe; type=adAccount"));

		assertThat(IntegratorSender.resolveSenderWhenNoCaller()).isNull();
	}
}
