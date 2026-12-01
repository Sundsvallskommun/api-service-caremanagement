package se.sundsvall.caremanagement.process.service;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.PlatformTransactionManager;
import se.sundsvall.caremanagement.core.service.ErrandService;
import se.sundsvall.caremanagement.core.spi.ErrandQueryService;
import se.sundsvall.caremanagement.process.api.model.ErrandProcessReport;
import se.sundsvall.caremanagement.process.api.model.ProcessActivity;
import se.sundsvall.caremanagement.process.api.model.ProcessError;
import se.sundsvall.caremanagement.process.api.model.ProcessSignal;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessActivityRepository;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessRepository;
import se.sundsvall.caremanagement.process.integration.db.ErrandProcessSignalRepository;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessActivityEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ErrandProcessSignalEntity;
import se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus;
import se.sundsvall.caremanagement.shared.ErrandAccessGuard;
import se.sundsvall.dept44.problem.ThrowableProblem;
import se.sundsvall.dept44.support.Identifier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.caremanagement.process.integration.db.model.ActivitySeverity.WARN;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.COMPLETED;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.FAILED;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.RUNNING;
import static se.sundsvall.caremanagement.process.integration.db.model.ProcessStatus.WAITING;
import static se.sundsvall.caremanagement.process.service.ErrandProcessService.CONCURRENCY_ACTIVITY_TYPE;

@ExtendWith(MockitoExtension.class)
class ErrandProcessServiceTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "namespace";
	private static final String ERRAND_ID = "errand-1";
	private static final String INSTANCE_ID = "instance-1";
	private static final String PROCESS_KEY = "rakel-ekonomiskt-bistand";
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
	private ErrandService errandServiceMock;

	@Mock
	private ErrandAccessGuard errandAccessGuardMock;

	@Mock
	private PlatformTransactionManager transactionManagerMock;

	@Captor
	private ArgumentCaptor<ErrandProcessEntity> processCaptor;

	@Captor
	private ArgumentCaptor<ErrandProcessActivityEntity> activityCaptor;

	@Captor
	private ArgumentCaptor<Iterable<ErrandProcessActivityEntity>> activitiesCaptor;

	@Captor
	private ArgumentCaptor<Iterable<ErrandProcessSignalEntity>> signalsCaptor;

	private ErrandProcessService service;

	@BeforeEach
	void setUp() {
		service = new ErrandProcessService(processRepositoryMock, activityRepositoryMock, signalRepositoryMock, errandQueryServiceMock, errandServiceMock,
			errandAccessGuardMock, transactionManagerMock, CLOCK);
		Identifier.set(Identifier.parse("pw-drakel; type=processEngine"));
	}

	@AfterEach
	void tearDown() {
		Identifier.remove();
	}

	@Test
	void reportRefusesABodyInstanceIdDifferentFromThePath() {
		final var report = report(WAITING).withProcessInstanceId("other");

		assertThatThrownBy(() -> service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasMessageContaining("differs from 'instance-1' in the path");

		verifyNoInteractions(processRepositoryMock, errandQueryServiceMock, errandServiceMock);
	}

	@Test
	void reportRefusesAMissingSender() {
		Identifier.remove();

		assertThatThrownBy(() -> service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(WAITING)))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasMessageContaining("X-Sent-By");

		verifyNoInteractions(processRepositoryMock, errandQueryServiceMock);
	}

	@Test
	void reportRefusesAnAdAccount() {
		Identifier.set(Identifier.parse("joe01doe; type=adAccount"));

		assertThatThrownBy(() -> service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(WAITING)))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasMessageContaining("not from an ad account");

		verifyNoInteractions(processRepositoryMock, errandQueryServiceMock);
	}

	@Test
	void reportRefusesAnotherSender() {
		Identifier.set(Identifier.parse("pw-alkt; type=processEngine"));

		assertThatThrownBy(() -> service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(WAITING)))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasMessageContaining("only from 'pw-drakel', not from 'pw-alkt'");

		verifyNoInteractions(processRepositoryMock, errandQueryServiceMock);
	}

	@Test
	void reportRefusesAnotherProcessService() {
		final var report = report(WAITING).withProcessService("pw-alkt");

		assertThatThrownBy(() -> service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasMessageContaining("'pw-alkt' is not 'pw-drakel'");

		verifyNoInteractions(processRepositoryMock, errandQueryServiceMock);
	}

	@Test
	void reportOnAnUnknownErrand() {
		assertThatThrownBy(() -> service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(WAITING)))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", NOT_FOUND);

		verify(errandQueryServiceMock).existsWithLock(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);
		verifyNoInteractions(processRepositoryMock, errandServiceMock);
	}

	@Test
	void firstReportCreatesTheInstanceFromThePathIdAndLinksTheErrand() {
		final var report = report(WAITING).withCurrentActivityId("wait").withError(ProcessError.create().withCode("RETRY").withMessage("message"));
		mockErrandExists();
		mockSaves();

		final var result = service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report);

		assertThat(result.created()).isTrue();
		assertThat(result.process().getProcessInstanceId()).isEqualTo(INSTANCE_ID);
		assertThat(result.process().getProcessStatus()).isEqualTo("WAITING");
		assertThat(result.process().getAwaitingSignals()).isEmpty();
		verify(processRepositoryMock).saveAndFlush(processCaptor.capture());
		assertThat(processCaptor.getValue()).satisfies(saved -> {
			assertThat(saved.getErrandId()).isEqualTo(ERRAND_ID);
			assertThat(saved.getMunicipalityId()).isEqualTo(MUNICIPALITY_ID);
			assertThat(saved.getNamespace()).isEqualTo(NAMESPACE);
			assertThat(saved.getProcessService()).isEqualTo("pw-drakel");
			assertThat(saved.getProcessKey()).isEqualTo(PROCESS_KEY);
			assertThat(saved.getProcessInstanceId()).isEqualTo(INSTANCE_ID);
			assertThat(saved.getCurrentActivityId()).isEqualTo("wait");
			assertThat(saved.getErrorCode()).isEqualTo("RETRY");
			assertThat(saved.getErrorMessage()).isEqualTo("message");
			assertThat(saved.isLive()).isTrue();
			assertThat(saved.getOutstandingExternalTaskId()).isNull();
		});
		verify(signalRepositoryMock).deleteAll(argThat(signals -> !signals.iterator().hasNext()));
		verify(signalRepositoryMock).saveAll(signalsCaptor.capture());
		assertThat(signalsCaptor.getValue()).isEmpty();
		verify(errandServiceMock).linkProcessInstanceIfUnlinked(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID);
		verifyNoInteractions(activityRepositoryMock);
	}

	@Test
	void firstReportWithTheSameBodyIdIsTaken() {
		mockErrandExists();
		mockSaves();

		final var result = service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(RUNNING).withProcessInstanceId(INSTANCE_ID).withExternalTaskId("task-1"));

		assertThat(result.created()).isTrue();
		verify(processRepositoryMock).saveAndFlush(processCaptor.capture());
		assertThat(processCaptor.getValue().getOutstandingExternalTaskId()).isEqualTo("task-1");
	}

	@Test
	void firstReportStoresActivitiesAndSignalsInOrder() {
		final var report = report(WAITING)
			.withActivities(List.of(ProcessActivity.create().withActivityType("PHASE").withActivityId("a")))
			.withAwaitingSignals(List.of(
				ProcessSignal.create().withName("approve").withLabel("Approve"),
				ProcessSignal.create().withName("reject").withLabel("Reject"),
				ProcessSignal.create().withName("approve").withLabel("Duplicate")));
		mockErrandExists();
		mockSaves();

		final var result = service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report);

		assertThat(result.process().getAwaitingSignals()).containsExactly(
			ProcessSignal.create().withName("approve").withLabel("Approve"),
			ProcessSignal.create().withName("reject").withLabel("Reject"));
		verify(activityRepositoryMock).saveAll(activitiesCaptor.capture());
		assertThat(activitiesCaptor.getValue()).singleElement().satisfies(activity -> {
			assertThat(activity.getErrandProcessId()).isEqualTo("row-1");
			assertThat(activity.getActivityId()).isEqualTo("a");
		});
		verify(signalRepositoryMock).saveAll(signalsCaptor.capture());
		assertThat(signalsCaptor.getValue()).extracting(ErrandProcessSignalEntity::getName, ErrandProcessSignalEntity::getSortOrder, ErrandProcessSignalEntity::getErrandProcessId)
			.containsExactly(tuple("approve", 0, "row-1"), tuple("reject", 1, "row-1"));
	}

	@Test
	void firstReportRefusedWhenTheErrandsProcessCompleted() {
		mockErrandExists();
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(instance("instance-0", COMPLETED)));

		assertThatThrownBy(() -> service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(WAITING)))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", CONFLICT)
			.hasMessageContaining("ran to its end");

		verify(processRepositoryMock, never()).saveAndFlush(any());
		verifyNoInteractions(errandServiceMock);
	}

	@Test
	void firstReportRefusedForAnotherProcessKey() {
		mockErrandExists();
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(instance("instance-0", FAILED).withProcessKey("other")));

		assertThatThrownBy(() -> service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(WAITING)))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", CONFLICT)
			.hasMessageContaining("runs a process other than");
	}

	@Test
	void firstReportRefusedWhileAnotherInstanceLives() {
		mockErrandExists();
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(instance("instance-0", RUNNING)));

		assertThatThrownBy(() -> service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(WAITING)))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", CONFLICT)
			.hasMessageContaining("already has a live process instance 'instance-0'");
	}

	@Test
	void firstReportOfFailedIsTakenWhileAnotherInstanceLives() {
		mockErrandExists();
		mockSaves();
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(instance("instance-0", RUNNING)));

		final var result = service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(FAILED));

		assertThat(result.created()).isTrue();
		assertThat(result.process().getProcessStatus()).isEqualTo("FAILED");
	}

	@Test
	void laterReportUpdatesTheInstanceAndReplacesItsSignals() {
		final var existing = instance(INSTANCE_ID, RUNNING);
		final var kept = ErrandProcessSignalEntity.create().withId("signal-1").withErrandProcessId("row-1").withName("approve").withLabel("Old").withSortOrder(1);
		final var dropped = ErrandProcessSignalEntity.create().withId("signal-2").withErrandProcessId("row-1").withName("reject");
		mockErrandExists();
		mockSaves();
		when(processRepositoryMock.findByProcessInstanceId(INSTANCE_ID)).thenReturn(Optional.of(existing));
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(existing));
		when(signalRepositoryMock.findByErrandProcessIdOrderBySortOrderAsc("row-1")).thenReturn(List.of(kept, dropped));

		final var result = service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID,
			report(WAITING).withCurrentActivityId("gate").withAwaitingSignals(List.of(ProcessSignal.create().withName("approve").withLabel("New"))));

		assertThat(result.created()).isFalse();
		assertThat(result.process().getProcessStatus()).isEqualTo("WAITING");
		assertThat(result.process().getCurrentActivityId()).isEqualTo("gate");
		assertThat(result.process().getAwaitingSignals()).containsExactly(ProcessSignal.create().withName("approve").withLabel("New"));
		verify(signalRepositoryMock).deleteAll(argThat(signals -> List.copyOf((Collection<ErrandProcessSignalEntity>) signals).equals(List.of(dropped))));
		verify(signalRepositoryMock).saveAll(signalsCaptor.capture());
		assertThat(signalsCaptor.getValue()).singleElement().satisfies(signal -> {
			assertThat(signal.getId()).isEqualTo("signal-1");
			assertThat(signal.getLabel()).isEqualTo("New");
			assertThat(signal.getSortOrder()).isZero();
		});
		verify(errandServiceMock).linkProcessInstanceIfUnlinked(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID);
	}

	@Test
	void laterReportWithoutSignalsClearsThem() {
		final var existing = instance(INSTANCE_ID, WAITING);
		final var stored = ErrandProcessSignalEntity.create().withId("signal-1").withName("approve");
		mockErrandExists();
		mockSaves();
		when(processRepositoryMock.findByProcessInstanceId(INSTANCE_ID)).thenReturn(Optional.of(existing));
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(existing));
		when(signalRepositoryMock.findByErrandProcessIdOrderBySortOrderAsc("row-1")).thenReturn(List.of(stored));

		final var result = service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(RUNNING).withAwaitingSignals(null).withActivities(null));

		assertThat(result.process().getAwaitingSignals()).isEmpty();
		verify(signalRepositoryMock).deleteAll(argThat(signals -> List.copyOf((Collection<ErrandProcessSignalEntity>) signals).equals(List.of(stored))));
		verifyNoInteractions(activityRepositoryMock);
	}

	@Test
	void reportRefusedForAnInstanceOfAnotherErrand() {
		mockErrandExists();
		when(processRepositoryMock.findByProcessInstanceId(INSTANCE_ID)).thenReturn(Optional.of(instance(INSTANCE_ID, RUNNING).withErrandId("errand-2")));

		assertThatThrownBy(() -> service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(WAITING)))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", CONFLICT)
			.hasMessageContaining("belongs to another errand");
	}

	@Test
	void reportRefusedForAnotherProcessKeyOnTheInstance() {
		mockErrandExists();
		when(processRepositoryMock.findByProcessInstanceId(INSTANCE_ID)).thenReturn(Optional.of(instance(INSTANCE_ID, RUNNING).withProcessKey("other")));

		assertThatThrownBy(() -> service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(WAITING)))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", CONFLICT);
	}

	@Test
	void reportRefusedWhenAnotherInstanceLives() {
		final var existing = instance(INSTANCE_ID, FAILED);
		mockErrandExists();
		when(processRepositoryMock.findByProcessInstanceId(INSTANCE_ID)).thenReturn(Optional.of(existing));
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(instance("instance-2", RUNNING), existing));

		assertThatThrownBy(() -> service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(RUNNING)))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", CONFLICT);
	}

	@Test
	void reportOnACompletedInstanceLeavesItAsItIsButStoresActivities() {
		final var existing = instance(INSTANCE_ID, COMPLETED);
		mockErrandExists();
		when(processRepositoryMock.findByProcessInstanceId(INSTANCE_ID)).thenReturn(Optional.of(existing));

		final var result = service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID,
			report(RUNNING).withActivities(List.of(ProcessActivity.create().withActivityType("PHASE"))));

		assertThat(result.created()).isFalse();
		assertThat(result.process().getProcessStatus()).isEqualTo("COMPLETED");
		verify(processRepositoryMock, never()).saveAndFlush(any());
		verify(activityRepositoryMock).saveAll(any());
		verifyNoInteractions(signalRepositoryMock);
	}

	@Test
	void reportOnAFailedInstanceIsSettledOnceAnotherCompleted() {
		final var existing = instance(INSTANCE_ID, FAILED);
		mockErrandExists();
		when(processRepositoryMock.findByProcessInstanceId(INSTANCE_ID)).thenReturn(Optional.of(existing));
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(instance("instance-2", COMPLETED), existing));

		final var result = service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(RUNNING));

		assertThat(result.process().getProcessStatus()).isEqualTo("FAILED");
		verify(processRepositoryMock, never()).saveAndFlush(any());
	}

	@Test
	void reportOnAFailedInstanceBringsItBackWhenNoneCompleted() {
		final var existing = instance(INSTANCE_ID, FAILED);
		mockErrandExists();
		mockSaves();
		when(processRepositoryMock.findByProcessInstanceId(INSTANCE_ID)).thenReturn(Optional.of(existing));
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(existing));

		final var result = service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(RUNNING));

		assertThat(result.process().getProcessStatus()).isEqualTo("RUNNING");
		assertThat(existing.isLive()).isTrue();
	}

	@Test
	void reportOfCompletedOnACompletedInstanceIsTaken() {
		final var existing = instance(INSTANCE_ID, COMPLETED);
		mockErrandExists();
		mockSaves();
		when(processRepositoryMock.findByProcessInstanceId(INSTANCE_ID)).thenReturn(Optional.of(existing));
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(existing));

		service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(COMPLETED));

		verify(processRepositoryMock).saveAndFlush(existing);
	}

	@Test
	void secondTaskRunningWhileAnotherWorksIsLoggedOnce() {
		final var existing = instance(INSTANCE_ID, RUNNING).withOutstandingExternalTaskId("task-1");
		mockErrandExists();
		mockSaves();
		when(processRepositoryMock.findByProcessInstanceId(INSTANCE_ID)).thenReturn(Optional.of(existing));
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(existing));

		service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(RUNNING).withExternalTaskId("task-2"));

		assertThat(existing.getOutstandingExternalTaskId()).isEqualTo("task-2");
		verify(activityRepositoryMock).existsByErrandProcessIdAndActivityType("row-1", CONCURRENCY_ACTIVITY_TYPE);
		verify(activityRepositoryMock).save(activityCaptor.capture());
		assertThat(activityCaptor.getValue()).satisfies(activity -> {
			assertThat(activity.getErrandProcessId()).isEqualTo("row-1");
			assertThat(activity.getErrandId()).isEqualTo(ERRAND_ID);
			assertThat(activity.getExternalTaskId()).isEqualTo("task-2");
			assertThat(activity.getActivityType()).isEqualTo(CONCURRENCY_ACTIVITY_TYPE);
			assertThat(activity.getSeverity()).isEqualTo(WARN);
			assertThat(activity.getErrorCode()).isEqualTo("CONCURRENT_EXTERNAL_TASKS");
			assertThat(activity.getMessage()).contains("'task-2'", "'task-1'");
			assertThat(activity.getOccurredAt()).isEqualTo(OffsetDateTime.now(CLOCK));
		});
	}

	@Test
	void concurrencyAlreadyLoggedIsNotLoggedAgain() {
		final var existing = instance(INSTANCE_ID, RUNNING).withOutstandingExternalTaskId("task-1");
		mockErrandExists();
		mockSaves();
		when(processRepositoryMock.findByProcessInstanceId(INSTANCE_ID)).thenReturn(Optional.of(existing));
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(existing));
		when(activityRepositoryMock.existsByErrandProcessIdAndActivityType("row-1", CONCURRENCY_ACTIVITY_TYPE)).thenReturn(true);

		service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(RUNNING).withExternalTaskId("task-2"));

		verify(activityRepositoryMock, never()).save(any());
	}

	@Test
	void theWorkingTaskReportingAgainFreesThePlace() {
		final var existing = instance(INSTANCE_ID, RUNNING).withOutstandingExternalTaskId("task-1");
		mockErrandExists();
		mockSaves();
		when(processRepositoryMock.findByProcessInstanceId(INSTANCE_ID)).thenReturn(Optional.of(existing));
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(existing));

		service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(WAITING).withExternalTaskId("task-1"));

		assertThat(existing.getOutstandingExternalTaskId()).isNull();
		verifyNoInteractions(activityRepositoryMock);
	}

	@Test
	void anotherTaskReportingWithoutRunningLeavesThePlace() {
		final var existing = instance(INSTANCE_ID, RUNNING).withOutstandingExternalTaskId("task-1");
		mockErrandExists();
		mockSaves();
		when(processRepositoryMock.findByProcessInstanceId(INSTANCE_ID)).thenReturn(Optional.of(existing));
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(existing));

		service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(WAITING).withExternalTaskId("task-2"));

		assertThat(existing.getOutstandingExternalTaskId()).isEqualTo("task-1");
	}

	@Test
	void theSameTaskReportingRunningAgainIsNoConcurrency() {
		final var existing = instance(INSTANCE_ID, RUNNING).withOutstandingExternalTaskId("task-1");
		mockErrandExists();
		mockSaves();
		when(processRepositoryMock.findByProcessInstanceId(INSTANCE_ID)).thenReturn(Optional.of(existing));
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(existing));

		service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(RUNNING).withExternalTaskId("task-1"));

		assertThat(existing.getOutstandingExternalTaskId()).isNull();
		verifyNoInteractions(activityRepositoryMock);
	}

	@Test
	void replayedActivitiesAreLeftOut() {
		final var existing = instance(INSTANCE_ID, RUNNING);
		mockErrandExists();
		mockSaves();
		when(processRepositoryMock.findByProcessInstanceId(INSTANCE_ID)).thenReturn(Optional.of(existing));
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(existing));
		when(activityRepositoryMock.findByErrandProcessIdAndExternalTaskId("row-1", "task-1"))
			.thenReturn(List.of(ErrandProcessActivityEntity.create().withActivityId("a"), ErrandProcessActivityEntity.create()));

		service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(WAITING).withExternalTaskId("task-1").withActivities(List.of(
			ProcessActivity.create().withActivityType("PHASE").withActivityId("a"),
			ProcessActivity.create().withActivityType("PHASE").withActivityId("b"),
			ProcessActivity.create().withActivityType("PHASE").withActivityId("b"),
			ProcessActivity.create().withActivityType("NOTE"))));

		verify(activityRepositoryMock).saveAll(activitiesCaptor.capture());
		assertThat(activitiesCaptor.getValue()).extracting(ErrandProcessActivityEntity::getActivityId).containsExactly("b", null);
	}

	@Test
	void activitiesWithoutExternalTaskAreAllStored() {
		mockErrandExists();
		mockSaves();

		service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(WAITING).withActivities(List.of(
			ProcessActivity.create().withActivityType("PHASE").withActivityId("a"),
			ProcessActivity.create().withActivityType("PHASE").withActivityId("a"))));

		verify(activityRepositoryMock, never()).findByErrandProcessIdAndExternalTaskId(any(), any());
		verify(activityRepositoryMock).saveAll(activitiesCaptor.capture());
		assertThat(activitiesCaptor.getValue()).hasSize(2);
	}

	@Test
	void reportIsTriedOnceMoreAfterLosingARace() {
		mockErrandExists();
		when(processRepositoryMock.saveAndFlush(any()))
			.thenThrow(new DataIntegrityViolationException("duplicate"))
			.thenAnswer(invocation -> invocation.<ErrandProcessEntity>getArgument(0).withId("row-1"));
		when(signalRepositoryMock.saveAll(any())).thenAnswer(invocation -> new ArrayList<>(invocation.<Collection<ErrandProcessSignalEntity>>getArgument(0)));

		final var result = service.reportProcess(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, report(WAITING));

		assertThat(result.created()).isTrue();
		verify(processRepositoryMock, times(2)).saveAndFlush(any());
		verify(errandQueryServiceMock, times(2)).existsWithLock(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);
		verify(errandServiceMock).linkProcessInstanceIfUnlinked(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID);
	}

	@Test
	void readProcessesWithSignals() {
		final var waiting = instance("instance-2", WAITING).withId("row-2");
		final var failed = instance(INSTANCE_ID, FAILED);
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of(waiting, failed));
		when(signalRepositoryMock.findByErrandProcessIdInOrderBySortOrderAsc(List.of("row-2", "row-1")))
			.thenReturn(List.of(ErrandProcessSignalEntity.create().withErrandProcessId("row-2").withName("approve")));

		final var result = service.readProcesses(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);

		verify(errandAccessGuardMock).verifyExistingErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);
		assertThat(result).hasSize(2);
		assertThat(result.getFirst().getAwaitingSignals()).extracting(ProcessSignal::getName).containsExactly("approve");
		assertThat(result.getLast().getAwaitingSignals()).isEmpty();
	}

	@Test
	void readProcessesOfAnErrandWithoutAny() {
		when(processRepositoryMock.findByErrandIdOrderByCreatedDesc(ERRAND_ID)).thenReturn(List.of());

		assertThat(service.readProcesses(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).isEmpty();

		verifyNoInteractions(signalRepositoryMock);
	}

	@Test
	void readProcessActivitiesRefusesAnUnsortableProperty() {
		final var pageable = PageRequest.of(0, 10, Sort.by("errandId"));

		assertThatThrownBy(() -> service.readProcessActivities(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, null, pageable))
			.isInstanceOf(ThrowableProblem.class)
			.hasFieldOrPropertyWithValue("status", BAD_REQUEST)
			.hasMessageContaining("cannot be sorted by 'errandId'");

		verifyNoInteractions(errandAccessGuardMock, activityRepositoryMock);
	}

	@Test
	void readProcessActivitiesOfTheErrand() {
		final var pageable = PageRequest.of(0, 10, Sort.by("occurredAt"));
		when(activityRepositoryMock.findByErrandId(ERRAND_ID, pageable)).thenReturn(new PageImpl<>(List.of(
			ErrandProcessActivityEntity.create().withId("activity-1").withErrandProcessId("row-1").withSeverity(WARN),
			ErrandProcessActivityEntity.create().withId("activity-2").withSeverity(WARN)), pageable, 2));
		when(processRepositoryMock.findAllById(Set.of("row-1"))).thenReturn(List.of(instance(INSTANCE_ID, RUNNING), ErrandProcessEntity.create().withId("row-x")));

		final var result = service.readProcessActivities(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, null, pageable);

		verify(errandAccessGuardMock).verifyExistingErrand(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID);
		assertThat(result.getContent()).extracting(ProcessActivity::getId, ProcessActivity::getProcessInstanceId)
			.containsExactly(tuple("activity-1", INSTANCE_ID), tuple("activity-2", null));
	}

	@Test
	void readProcessActivitiesWithoutInstancesReadsNoInstances() {
		final var pageable = PageRequest.of(0, 10);
		when(activityRepositoryMock.findByErrandId(ERRAND_ID, pageable)).thenReturn(new PageImpl<>(List.of(), pageable, 0));

		assertThat(service.readProcessActivities(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, null, pageable)).isEmpty();

		verifyNoInteractions(processRepositoryMock);
	}

	@Test
	void readProcessActivitiesOfOneInstance() {
		final var pageable = PageRequest.of(0, 10);
		when(processRepositoryMock.findByProcessInstanceIdAndErrandId(INSTANCE_ID, ERRAND_ID)).thenReturn(Optional.of(instance(INSTANCE_ID, RUNNING)));
		when(activityRepositoryMock.findByErrandIdAndErrandProcessId(ERRAND_ID, "row-1", pageable))
			.thenReturn(new PageImpl<>(List.of(ErrandProcessActivityEntity.create().withId("activity-1").withErrandProcessId("row-1").withSeverity(WARN)), pageable, 1));

		final var result = service.readProcessActivities(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, pageable);

		assertThat(result.getContent()).extracting(ProcessActivity::getProcessInstanceId).containsExactly(INSTANCE_ID);
	}

	@Test
	void readProcessActivitiesOfAnUnknownInstanceIsEmpty() {
		final var pageable = PageRequest.of(0, 10);

		final var result = service.readProcessActivities(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID, INSTANCE_ID, pageable);

		assertThat(result).isEmpty();
		verifyNoMoreInteractions(activityRepositoryMock);
	}

	private void mockErrandExists() {
		when(errandQueryServiceMock.existsWithLock(MUNICIPALITY_ID, NAMESPACE, ERRAND_ID)).thenReturn(true);
	}

	private void mockSaves() {
		when(processRepositoryMock.saveAndFlush(any())).thenAnswer(invocation -> {
			final ErrandProcessEntity entity = invocation.getArgument(0);
			if (entity.getId() == null) {
				entity.setId("row-1");
			}
			return entity;
		});
		when(signalRepositoryMock.saveAll(any())).thenAnswer(invocation -> new ArrayList<>(invocation.<Collection<ErrandProcessSignalEntity>>getArgument(0)));
	}

	private static ErrandProcessEntity instance(final String processInstanceId, final ProcessStatus status) {
		final var entity = ErrandProcessEntity.create()
			.withId("row-1")
			.withErrandId(ERRAND_ID)
			.withProcessService("pw-drakel")
			.withProcessKey(PROCESS_KEY)
			.withProcessInstanceId(processInstanceId);
		entity.applyStatus(status, CLOCK);
		return entity;
	}

	private static ErrandProcessReport report(final ProcessStatus status) {
		return ErrandProcessReport.create()
			.withProcessService("pw-drakel")
			.withProcessKey(PROCESS_KEY)
			.withProcessStatus(status.name());
	}
}
