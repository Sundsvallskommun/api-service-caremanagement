package se.sundsvall.caremanagement.process.integration.db.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.COMPLETED;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.FAILED;

class ProcessStatusTest {

	@Test
	void terminalStates() {
		assertThat(ProcessStatus.values()).filteredOn(ProcessStatus::isTerminal).containsExactlyInAnyOrder(COMPLETED, FAILED);
	}
}
