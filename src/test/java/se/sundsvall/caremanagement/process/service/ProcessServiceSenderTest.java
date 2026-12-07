package se.sundsvall.caremanagement.process.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import se.sundsvall.dept44.support.Identifier;

import static org.assertj.core.api.Assertions.assertThat;

class ProcessServiceSenderTest {

	@AfterEach
	void removeIdentifier() {
		Identifier.remove();
	}

	@Test
	void isPwDrakel() {
		Identifier.set(Identifier.parse("pw-drakel; type=processEngine"));

		assertThat(ProcessServiceSender.isPwDrakel()).isTrue();
	}

	@Test
	void isPwDrakelWhenAnotherProcessService() {
		Identifier.set(Identifier.parse("pw-alkt; type=processEngine"));

		assertThat(ProcessServiceSender.isPwDrakel()).isFalse();
	}

	@Test
	void isPwDrakelWhenAdAccount() {
		Identifier.set(Identifier.parse("pw-drakel; type=adAccount"));

		assertThat(ProcessServiceSender.isPwDrakel()).isFalse();
	}

	@Test
	void isPwDrakelWithoutIdentifier() {
		assertThat(ProcessServiceSender.isPwDrakel()).isFalse();
	}
}
