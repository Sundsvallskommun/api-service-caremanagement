package se.sundsvall.caremanagement.process.service;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import se.sundsvall.caremanagement.core.spi.ErrandQueryService;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessActivityRepository;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessRepository;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessSignalRepository;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessActivityEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessSignalEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.dept44.support.Identifier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.caremanagement.process.integration.db.model.ActivitySeverity.INFO;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.COMPLETED;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.FAILED;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.WAITING;
import static se.sundsvall.caremanagement.process.service.ProcessSignalService.SIGNAL_ACTIVITY_TYPE;

@ExtendWith(MockitoExtension.class)
class ProcessSignalServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "namespace";
	private static final String ERRAND_ID = "errand-1";
	private static final String INSTANCE_ID = "instance-1";
	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneId.of("UTC"));

	@Mock
	private ErrandProcessRepository processRepositoryMock;

	@Mock
	private ErrandProcessActivityRepository activityRepositoryMock;

	@Mock
	private ErrandProcessSignalRepository signalRepositoryMock;

	@Mock
	private ErrandQueryService errandQueryServiceMock;

	@Mock
	private ProcessEventPublisher processEventPublisherMock;

	@Captor
	private ArgumentCaptor<ErrandProcessActivityEntity> activityCaptor;

	private ProcessSignalService service;

	@BeforeEach
	void setUp() {
		service = new ProcessSignalService(processRepositoryMock, activityRepositoryMock, signalRepositoryMock, errandQueryServiceMock, processEventPublisherMock, CLOCK);
		Identifier.set(Identifier.parse("joe01doe; type=adAccount"));
	}

	@AfterEach
	void tearDown() {
		Identifier.remove();
	}

	@Test
	void signalIsRecordedAndPublished() {
		mockErrandExists();
		mockInstance(WAITING);
		when(signalRepositoryMock.findByErrandProcessIdOrderBySortOrderAsc("row-1")).thenReturn(List.of(
			ErrandProcessSignalEntity.create().withName("reject"),
			ErrandProcessSignalEntity.create().withName("approve").withLabel("Approve")));

		service.signalProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, "approve");

		verify(activityRepositoryMock).save(activityCaptor.capture());
		assertThat(activityCaptor.getValue()).satisfies(activity -> {
			assertThat(activity.getErrandProcessId()).isEqualTo("row-1");
			assertThat(activity.getErrandId()).isEqualTo(ERRAND_ID);
			assertThat(activity.getActivityType()).isEqualTo(SIGNAL_ACTIVITY_TYPE);
			assertThat(activity.getActivityId()).isEqualTo("approve");
			assertThat(activity.getActivityName()).isEqualTo("Approve");
			assertThat(activity.getSeverity()).isEqualTo(INFO);
			assertThat(activity.getMessage()).isEqualTo("signal 'approve' sent by joe01doe");
			assertThat(activity.getOccurredAt()).isEqualTo(OffsetDateTime.now(CLOCK));
		});
		verify(processEventPublisherMock).publishSignal(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "approve");
	}

	@Test
	void signalToAFailedInstanceIsTaken() {
		mockErrandExists();
		mockInstance(FAILED);
		when(signalRepositoryMock.findByErrandProcessIdOrderBySortOrderAsc("row-1")).thenReturn(List.of(ErrandProcessSignalEntity.create().withName("cancel")));

		service.signalProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, "cancel");

		verify(processEventPublisherMock).publishSignal(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, "cancel");
	}

	@Test
	void signalWithoutSenderIsForbidden() {
		Identifier.remove();

		assertThatThrownBy(() -> service.signalProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, "approve"))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", FORBIDDEN);

		verifyNoInteractions(errandQueryServiceMock, processEventPublisherMock);
	}

	@Test
	void signalFromAnythingButAnAdAccountIsForbidden() {
		Identifier.set(Identifier.parse("pw-drakel; type=processEngine"));

		assertThatThrownBy(() -> service.signalProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, "approve"))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", FORBIDDEN)
			.hasMessageContaining("ad account");

		verifyNoInteractions(errandQueryServiceMock, processEventPublisherMock);
	}

	@Test
	void signalOnAnUnknownErrand() {
		assertThatThrownBy(() -> service.signalProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, "approve"))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", NOT_FOUND);

		verifyNoInteractions(processRepositoryMock, processEventPublisherMock);
	}

	@Test
	void signalToAnUnknownInstance() {
		mockErrandExists();

		assertThatThrownBy(() -> service.signalProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, "approve"))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", NOT_FOUND)
			.hasMessageContaining("has no process instance 'instance-1'");

		verifyNoInteractions(signalRepositoryMock, activityRepositoryMock, processEventPublisherMock);
	}

	@Test
	void signalToACompletedInstanceConflicts() {
		mockErrandExists();
		mockInstance(COMPLETED);

		assertThatThrownBy(() -> service.signalProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, "approve"))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", CONFLICT)
			.hasMessageContaining("has completed");

		verifyNoInteractions(signalRepositoryMock, activityRepositoryMock, processEventPublisherMock);
	}

	@Test
	void signalNotAwaitedConflicts() {
		mockErrandExists();
		mockInstance(WAITING);
		when(signalRepositoryMock.findByErrandProcessIdOrderBySortOrderAsc("row-1")).thenReturn(List.of(ErrandProcessSignalEntity.create().withName("Approve")));

		assertThatThrownBy(() -> service.signalProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, "approve"))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", CONFLICT)
			.hasMessageContaining("does not wait for the signal 'approve'");

		verifyNoInteractions(activityRepositoryMock, processEventPublisherMock);
	}

	private void mockErrandExists() {
		when(errandQueryServiceMock.existsWithLock(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(true);
	}

	private void mockInstance(final ProcessStatus status) {
		final var entity = ErrandProcessEntity.create().withId("row-1").withErrandId(ERRAND_ID).withProcessInstanceId(INSTANCE_ID);
		entity.applyStatus(status, CLOCK);
		when(processRepositoryMock.findByProcessInstanceIdAndErrandId(INSTANCE_ID, ERRAND_ID)).thenReturn(Optional.of(entity));
	}
}
