package se.sundsvall.caremanagement.process.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessRepository;
import se.sundsvall.caremanagement.process.integration.db.ProcessEventOutboxRepository;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessEventOutboxEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus;
import se.sundsvall.caremanagement.process.service.scheduler.ProcessEventDirectRun;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProcessEventPublisherTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final String ERRAND_ID = "f0882f1d-06bc-47fd-b017-1d8307f5ce95";

	@Mock
	private ProcessEventOutboxRepository outboxRepositoryMock;

	@Mock
	private ErrandProcessRepository processRepositoryMock;

	@Mock
	private ProcessEventDirectRun directRunMock;

	@InjectMocks
	private ProcessEventPublisher publisher;

	@Captor
	private ArgumentCaptor<ProcessEventOutboxEntity> rowCaptor;

	@AfterEach
	void clearSynchronization() {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	@Test
	void publishStart() {
		publisher.publishStart(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "rakel-ekonomiskt-bistand",
			new ProcessStartVariables("applicant", "coApplicant", "2026-12", "2026-10-01", "2026-12-31"));

		verify(outboxRepositoryMock).save(rowCaptor.capture());
		verify(directRunMock).relayAfterCommit(ERRAND_ID);
		assertThat(rowCaptor.getValue()).satisfies(row -> {
			assertBase(row, "CREATE", "ERRAND");
			assertThat(row.getProcessKey()).isEqualTo("rakel-ekonomiskt-bistand");
			assertThat(row.getStartAllowed()).isTrue();
			assertThat(row.getStartVariables()).isEqualTo(
				"{\"applicant\":\"applicant\",\"coApplicant\":\"coApplicant\",\"applicationMonth\":\"2026-12\",\"fromDate\":\"2026-10-01\",\"toDate\":\"2026-12-31\"}");
			assertThat(row.getDecision()).isNull();
			assertThat(row.getSignalName()).isNull();
		});
	}

	@Test
	void publishStartAfterACompletedProcess() {
		when(processRepositoryMock.existsByErrandIdAndProcessStatus(ERRAND_ID, ProcessStatus.COMPLETED)).thenReturn(true);

		publisher.publishStart(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "rakel-ekonomiskt-bistand", new ProcessStartVariables("applicant", null, null, null, null));

		verify(outboxRepositoryMock).save(rowCaptor.capture());
		assertThat(rowCaptor.getValue().getStartAllowed()).isFalse();
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = " ")
	void publishStartWithoutProcessKey(final String processKey) {
		final var variables = new ProcessStartVariables("applicant", null, null, null, null);

		assertThatIllegalArgumentException()
			.isThrownBy(() -> publisher.publishStart(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, processKey, variables))
			.withMessage("processKey must not be blank");
		verifyNoInteractions(outboxRepositoryMock, directRunMock);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"APPROVED", "REJECTED"
	})
	void publishDecision(final String decision) {
		publisher.publishDecision(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, decision);

		verify(outboxRepositoryMock).save(rowCaptor.capture());
		assertThat(rowCaptor.getValue()).satisfies(row -> {
			assertBase(row, "UPDATE", "DECISION");
			assertThat(row.getDecision()).isEqualTo(decision);
			assertThat(row.getStartAllowed()).isFalse();
			assertThat(row.getProcessKey()).isNull();
			assertThat(row.getStartVariables()).isNull();
			assertThat(row.getSignalName()).isNull();
		});
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = "MAYBE")
	void publishDecisionWithoutValidDecision(final String decision) {
		assertThatIllegalArgumentException()
			.isThrownBy(() -> publisher.publishDecision(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, decision));
		verifyNoInteractions(outboxRepositoryMock, directRunMock);
	}

	@Test
	void publishWithdrawal() {
		publisher.publishWithdrawal(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		verify(outboxRepositoryMock).save(rowCaptor.capture());
		assertThat(rowCaptor.getValue()).satisfies(row -> {
			assertBase(row, "UPDATE", "WITHDRAWN");
			assertThat(row.getStartAllowed()).isFalse();
		});
	}

	@Test
	void publishDeletion() {
		publisher.publishDeletion(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		verify(outboxRepositoryMock).save(rowCaptor.capture());
		assertThat(rowCaptor.getValue()).satisfies(row -> {
			assertBase(row, "DELETE", "ERRAND");
			assertThat(row.getStartAllowed()).isFalse();
			assertThat(row.getProcessKey()).isNull();
		});
		verify(directRunMock).relayAfterCommit(ERRAND_ID);
	}

	@Test
	void publishSignal() {
		publisher.publishSignal(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "PaymentDecisionReceived");

		verify(outboxRepositoryMock).save(rowCaptor.capture());
		assertThat(rowCaptor.getValue()).satisfies(row -> {
			assertBase(row, "UPDATE", "SIGNAL");
			assertThat(row.getSignalName()).isEqualTo("PaymentDecisionReceived");
		});
	}

	@ParameterizedTest
	@NullAndEmptySource
	@ValueSource(strings = " ")
	void publishSignalWithoutName(final String signalName) {
		assertThatIllegalArgumentException()
			.isThrownBy(() -> publisher.publishSignal(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, signalName))
			.withMessage("signalName must not be blank");
		verifyNoInteractions(outboxRepositoryMock, directRunMock);
	}

	@Test
	void publishRelaysOncePerErrandAfterTheCommit() {
		TransactionSynchronizationManager.initSynchronization();

		publisher.publishWithdrawal(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);
		publisher.publishDecision(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "APPROVED");
		publisher.publishWithdrawal(MUNICIPALITY_ID, NAMESPACE, "other-errand");

		verify(outboxRepositoryMock, times(3)).save(any());
		verifyNoInteractions(directRunMock);
		final var synchronizations = TransactionSynchronizationManager.getSynchronizations();
		assertThat(synchronizations).hasSize(2);

		synchronizations.forEach(TransactionSynchronization::afterCommit);

		verify(directRunMock).relayAfterCommit(ERRAND_ID);
		verify(directRunMock).relayAfterCommit("other-errand");
		verifyNoMoreInteractions(directRunMock);
	}

	@Test
	void publishRelaysDirectlyWithoutTransaction() {
		publisher.publishWithdrawal(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		verify(directRunMock).relayAfterCommit(ERRAND_ID);
	}

	@Test
	void publishWhenSaveFailsWithoutTransaction() {
		final var failure = new IllegalStateException("database down");
		when(outboxRepositoryMock.save(any())).thenThrow(failure);

		assertThatThrownBy(() -> publisher.publishWithdrawal(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isSameAs(failure);
		verifyNoInteractions(directRunMock);
	}

	@Test
	void hasStartEvent() {
		when(outboxRepositoryMock.existsByErrandIdAndEventType(ERRAND_ID, "CREATE")).thenReturn(true);

		assertThat(publisher.hasStartEvent(ERRAND_ID)).isTrue();
	}

	private static void assertBase(final ProcessEventOutboxEntity row, final String eventType, final String eventSubType) {
		assertThat(row.getMunicipalityId()).isEqualTo(MUNICIPALITY_ID);
		assertThat(row.getNamespace()).isEqualTo(NAMESPACE);
		assertThat(row.getErrandId()).isEqualTo(ERRAND_ID);
		assertThat(row.getEventType()).isEqualTo(eventType);
		assertThat(row.getEventSubType()).isEqualTo(eventSubType);
		assertThat(row.getDeliveredAt()).isNull();
	}
}
