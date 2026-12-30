package se.sundsvall.caremanagement;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

import static org.assertj.core.api.Assertions.assertThatCode;

class ModulithVerificationTest {

	private final ApplicationModules modules = ApplicationModules.of(Application.class);

	@Test
	void modulesAreWellFormed() {
		assertThatCode(modules::verify).doesNotThrowAnyException();
	}

	@Test
	void writeDocumentation() {
		assertThatCode(() -> new Documenter(modules)
			.writeModulesAsPlantUml()
			.writeIndividualModulesAsPlantUml()
			.writeDocumentation()).doesNotThrowAnyException();
	}
}
