package se.sundsvall.caremanagement.process.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;
import se.sundsvall.caremanagement.Application;
import se.sundsvall.caremanagement.process.integration.db.ProcessEventOutboxRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

@SpringBootTest(classes = Application.class)
@ActiveProfiles("junit")
class ProcessEventRollbackTest {

	@MockitoSpyBean
	private ProcessEventOutboxRepository outboxRepository;

	@Autowired
	private ProcessEventPublisher publisher;

	@Autowired
	private TransactionTemplate transactionTemplate;

	@Test
	void aRowThatCannotBeWrittenRollsBackTheCallersTransaction() {
		doThrow(new IllegalStateException("database down")).when(outboxRepository).save(any());

		final boolean rollbackOnly = transactionTemplate.execute(status -> {
			try {
				publisher.publishWithdrawal("2281", "FINANCIAL_ASSISTANCE", "f0882f1d-06bc-47fd-b017-1d8307f5ce95");
			} catch (final IllegalStateException _) {
				// The caller sees the failure; what matters here is the state the transaction is left in.
			}
			final var marked = status.isRollbackOnly();
			status.setRollbackOnly();
			return marked;
		});

		assertThat(rollbackOnly).isTrue();
	}
}
