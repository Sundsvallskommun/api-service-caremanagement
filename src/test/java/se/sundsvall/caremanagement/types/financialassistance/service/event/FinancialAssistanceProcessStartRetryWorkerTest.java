package se.sundsvall.caremanagement.types.financialassistance.service.event;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import se.sundsvall.caremanagement.core.api.model.Errand;
import se.sundsvall.caremanagement.core.service.event.ErrandCreated;
import se.sundsvall.caremanagement.core.spi.ErrandQueryService;
import se.sundsvall.caremanagement.process.service.ProcessEventPublisher;
import se.sundsvall.caremanagement.types.financialassistance.service.event.FinancialAssistanceErrandCreatedProcessor.Outcome;

import static java.time.temporal.ChronoUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUGS;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUG_NEW;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.SLUG_RENEWAL;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_RECEIVED;
import static se.sundsvall.caremanagement.types.financialassistance.configuration.FinancialAssistanceModuleConfig.STATUS_WITHDRAWN;

@ExtendWith(MockitoExtension.class)
class FinancialAssistanceProcessStartRetryWorkerTest {

	private static final String MUNICIPALITY_ID = "2281";
	private static final String NAMESPACE = "FINANCIAL_ASSISTANCE";
	private static final Duration MIN_AGE = Duration.ofMinutes(10);
	private static final Duration MAX_AGE = Duration.ofDays(7);

	@Mock
	private ErrandQueryService errandQueryServiceMock;

	@Mock
	private ProcessEventPublisher processEventPublisherMock;

	@Mock
	private FinancialAssistanceErrandCreatedProcessor processorMock;

	private FinancialAssistanceProcessStartRetryWorker worker;

	@BeforeEach
	void setUp() {
		worker = worker(true);
	}

	@Test
	void selectsUnstartedErrandsBetweenMaxAgeAndMinAge() {
		whenSelected();

		final var result = worker.retryUnstarted();

		final var from = ArgumentCaptor.forClass(OffsetDateTime.class);
		final var to = ArgumentCaptor.forClass(OffsetDateTime.class);
		verify(errandQueryServiceMock).findWithoutProcessInstance(eq(MUNICIPALITY_ID), eq(NAMESPACE), eq(SLUGS), eq(STATUS_RECEIVED), from.capture(), to.capture());
		assertThat(from.getValue()).isCloseTo(OffsetDateTime.now().minus(MAX_AGE).minusHours(24), within(5, SECONDS));
		assertThat(to.getValue()).isCloseTo(OffsetDateTime.now().minus(MIN_AGE), within(5, SECONDS));
		assertThat(result).isEqualTo(new FinancialAssistanceProcessStartRetryWorker.Result(0, 0, 0, 0, 0, 0));
		verifyNoInteractions(processEventPublisherMock, processorMock);
	}

	@Test
	void classifiesAndStartsAnErrandWithoutAStart() {
		final var errand = errand("e1", SLUG_RENEWAL, Duration.ofHours(1)).withAssignedUserId("jane01doe");
		whenSelected(errand);
		whenStillUnstarted(errand);
		when(processEventPublisherMock.hasStartEvent("e1")).thenReturn(false, true);
		when(processorMock.assignAndClassify(any())).thenReturn(Outcome.PROCEED);

		final var result = worker.retryUnstarted();

		assertThat(result).isEqualTo(new FinancialAssistanceProcessStartRetryWorker.Result(1, 1, 0, 0, 0, 0));
		final var classified = ArgumentCaptor.forClass(ErrandCreated.class);
		final var order = inOrder(processorMock);
		order.verify(processorMock).assignAndClassify(classified.capture());
		order.verify(processorMock).startProcess(classified.getValue());
		assertThat(classified.getValue()).satisfies(event -> {
			assertThat(event.errandId()).isEqualTo("e1");
			assertThat(event.typeSlug()).isEqualTo(SLUG_RENEWAL);
			assertThat(event.assignedUserId()).isEqualTo("jane01doe");
		});
	}

	@Test
	void leavesAnErrandWhoseStartIsAlreadyWritten() {
		final var errand = errand("e1", SLUG_RENEWAL, Duration.ofHours(1));
		whenSelected(errand);
		when(processEventPublisherMock.hasStartEvent("e1")).thenReturn(true);

		final var result = worker.retryUnstarted();

		assertThat(result).isEqualTo(new FinancialAssistanceProcessStartRetryWorker.Result(1, 0, 1, 0, 0, 0));
		verifyNoInteractions(processorMock);
		verify(errandQueryServiceMock, never()).findErrand(any(), any(), any());
	}

	@Test
	void skipsAnErrandThatMovedOnSinceTheBatchWasRead() {
		final var errand = errand("e1", SLUG_RENEWAL, Duration.ofHours(1));
		whenSelected(errand);
		when(errandQueryServiceMock.findErrand(MUNICIPALITY_ID, NAMESPACE, "e1")).thenReturn(Optional.of(errand("e1", SLUG_RENEWAL, Duration.ofHours(1)).withStatus(STATUS_WITHDRAWN)));

		final var result = worker.retryUnstarted();

		assertThat(result).isEqualTo(new FinancialAssistanceProcessStartRetryWorker.Result(1, 0, 0, 0, 0, 0));
		verifyNoInteractions(processorMock);
	}

	@Test
	void skipsAnErrandThatGotAProcessSinceTheBatchWasRead() {
		final var errand = errand("e1", SLUG_RENEWAL, Duration.ofHours(1));
		whenSelected(errand);
		when(errandQueryServiceMock.findErrand(MUNICIPALITY_ID, NAMESPACE, "e1")).thenReturn(Optional.of(errand("e1", SLUG_RENEWAL, Duration.ofHours(1)).withProcessInstanceId("instance")));

		assertThat(worker.retryUnstarted()).isEqualTo(new FinancialAssistanceProcessStartRetryWorker.Result(1, 0, 0, 0, 0, 0));
		verifyNoInteractions(processorMock);
	}

	@Test
	void holdsAFrozenErrandAndSkipsOneWithoutData() {
		final var frozen = errand("e1", SLUG_RENEWAL, Duration.ofHours(1));
		final var empty = errand("e2", SLUG_NEW, Duration.ofHours(1));
		whenSelected(frozen, empty);
		whenStillUnstarted(frozen);
		whenStillUnstarted(empty);
		when(processorMock.assignAndClassify(any())).thenReturn(Outcome.FROZEN, Outcome.NOT_FINANCIAL_ASSISTANCE);

		final var result = worker.retryUnstarted();

		assertThat(result).isEqualTo(new FinancialAssistanceProcessStartRetryWorker.Result(2, 0, 0, 1, 0, 0));
		verify(processorMock, never()).startProcess(any());
	}

	@Test
	void countsAStartThatWasNotWrittenAsFailed() {
		final var errand = errand("e1", SLUG_RENEWAL, Duration.ofHours(1));
		whenSelected(errand);
		whenStillUnstarted(errand);
		when(processEventPublisherMock.hasStartEvent("e1")).thenReturn(false);
		when(processorMock.assignAndClassify(any())).thenReturn(Outcome.PROCEED);

		assertThat(worker.retryUnstarted()).isEqualTo(new FinancialAssistanceProcessStartRetryWorker.Result(1, 0, 0, 0, 1, 0));
	}

	@Test
	void keepsAFailureToItsErrand() {
		final var failing = errand("e1", SLUG_RENEWAL, Duration.ofHours(1));
		final var fine = errand("e2", SLUG_RENEWAL, Duration.ofHours(1));
		whenSelected(failing, fine);
		whenStillUnstarted(failing);
		whenStillUnstarted(fine);
		when(processEventPublisherMock.hasStartEvent("e1")).thenReturn(false);
		when(processEventPublisherMock.hasStartEvent("e2")).thenReturn(false, true);
		when(processorMock.assignAndClassify(any())).thenReturn(Outcome.PROCEED);
		doThrow(new IllegalStateException("database down")).when(processorMock).startProcess(eventFor("e1"));

		final var logs = capturingLogs(() -> assertThat(worker.retryUnstarted())
			.isEqualTo(new FinancialAssistanceProcessStartRetryWorker.Result(2, 1, 0, 0, 1, 0)));

		assertThat(logs).anySatisfy(event -> {
			assertThat(event.getLevel()).isEqualTo(Level.WARN);
			assertThat(event.getFormattedMessage()).contains("e1").contains("IllegalStateException").doesNotContain("database down");
		});
	}

	@Test
	void ignoresAnErrandOfAnotherType() {
		whenSelected(errand("e1", "some-other-type", Duration.ofHours(1)));

		assertThat(worker.retryUnstarted()).isEqualTo(new FinancialAssistanceProcessStartRetryWorker.Result(0, 0, 0, 0, 0, 0));
		verifyNoInteractions(processEventPublisherMock, processorMock);
	}

	@Test
	void anErrandOlderThanMaxAgeIsNotRetriedButReportedOnce() {
		final var agedOut = errand("old-1", SLUG_RENEWAL, MAX_AGE.plusHours(2));
		whenSelected(agedOut);

		final var firstRun = capturingLogs(() -> assertThat(worker.retryUnstarted())
			.isEqualTo(new FinancialAssistanceProcessStartRetryWorker.Result(0, 0, 0, 0, 0, 1)));
		final var secondRun = capturingLogs(() -> assertThat(worker.retryUnstarted())
			.isEqualTo(new FinancialAssistanceProcessStartRetryWorker.Result(0, 0, 0, 0, 0, 1)));

		verifyNoInteractions(processEventPublisherMock, processorMock);
		assertThat(firstRun).singleElement().satisfies(event -> {
			assertThat(event.getLevel()).isEqualTo(Level.ERROR);
			assertThat(event.getFormattedMessage()).contains("old-1").contains("PT168H").contains("by hand");
		});
		assertThat(secondRun).isEmpty();
	}

	@Test
	void anAgedOutErrandIsReportedAgainOnceTheNodeHasForgottenIt() {
		final var agedOut = errand("old-1", SLUG_RENEWAL, MAX_AGE.plusHours(2));
		final var other = errand("old-2", SLUG_NEW, MAX_AGE.plusHours(3));
		when(errandQueryServiceMock.findWithoutProcessInstance(eq(MUNICIPALITY_ID), eq(NAMESPACE), any(), eq(STATUS_RECEIVED), any(), any()))
			.thenReturn(List.of(agedOut, other))
			.thenReturn(List.of(other))
			.thenReturn(List.of(agedOut, other));

		final var first = capturingLogs(worker::retryUnstarted);
		final var second = capturingLogs(worker::retryUnstarted);
		final var third = capturingLogs(worker::retryUnstarted);

		assertThat(first).extracting(ILoggingEvent::getLevel).containsExactly(Level.ERROR, Level.ERROR);
		assertThat(second).isEmpty();
		assertThat(third).singleElement().satisfies(event -> assertThat(event.getFormattedMessage()).contains("old-1"));
	}

	@Test
	void doesNothingWhenSwitchedOff() {
		final var result = worker(false).retryUnstarted();

		assertThat(result).isEqualTo(new FinancialAssistanceProcessStartRetryWorker.Result(0, 0, 0, 0, 0, 0));
		verifyNoInteractions(errandQueryServiceMock, processEventPublisherMock, processorMock);
	}

	private FinancialAssistanceProcessStartRetryWorker worker(final boolean enabled) {
		return new FinancialAssistanceProcessStartRetryWorker(errandQueryServiceMock, processEventPublisherMock, processorMock,
			new FinancialAssistanceProcessStartRetryProperties(enabled, MUNICIPALITY_ID, NAMESPACE, MIN_AGE, MAX_AGE));
	}

	private static Errand errand(final String id, final String typeSlug, final Duration age) {
		return Errand.create()
			.withId(id)
			.withMunicipalityId(MUNICIPALITY_ID)
			.withNamespace(NAMESPACE)
			.withTypeSlug(typeSlug)
			.withStatus(STATUS_RECEIVED)
			.withReporterUserId("reporter")
			.withCreated(OffsetDateTime.now().minus(age));
	}

	private static ErrandCreated eventFor(final String errandId) {
		return argThat(event -> event != null && errandId.equals(event.errandId()));
	}

	private void whenSelected(final Errand... errands) {
		when(errandQueryServiceMock.findWithoutProcessInstance(eq(MUNICIPALITY_ID), eq(NAMESPACE), any(), eq(STATUS_RECEIVED), any(), any()))
			.thenReturn(List.of(errands));
	}

	private void whenStillUnstarted(final Errand errand) {
		when(errandQueryServiceMock.findErrand(MUNICIPALITY_ID, NAMESPACE, errand.getId())).thenReturn(Optional.of(errand));
	}

	/** Runs the action with an appender on the worker's logger (level pinned to DEBUG) and returns what it logged. */
	private static List<ILoggingEvent> capturingLogs(final Runnable action) {
		final var logger = (Logger) LoggerFactory.getLogger(FinancialAssistanceProcessStartRetryWorker.class);
		final var originalLevel = logger.getLevel();
		final var appender = new ListAppender<ILoggingEvent>();
		appender.start();
		logger.addAppender(appender);
		logger.setLevel(Level.DEBUG);
		try {
			action.run();
			return List.copyOf(appender.list);
		} finally {
			logger.detachAppender(appender);
			logger.setLevel(originalLevel);
		}
	}
}
