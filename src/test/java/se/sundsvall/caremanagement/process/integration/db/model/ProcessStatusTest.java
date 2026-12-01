package se.sundsvall.caremanagement.process.integration.db.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.COMPLETED;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.FAILED;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.RETRYING;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.RUNNING;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.WAITING;

class ProcessStatusTest {

	@Test
	void terminalStates() {
		assertThat(ProcessStatus.values()).filteredOn(ProcessStatus::isTerminal).containsExactlyInAnyOrder(COMPLETED, FAILED);
	}

	@Test
	void statesTakingSignals() {
		assertThat(ProcessStatus.values()).filteredOn(ProcessStatus::isTakingSignals).containsExactlyInAnyOrder(RUNNING, WAITING, RETRYING, FAILED);
	}
}
