package se.sundsvall.caremanagement.process.service.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.process.integration.pwdrakel.PwDrakelUnavailableException;
import se.sundsvall.dept44.requestid.RequestId;

import static se.sundsvall.caremanagement.process.service.scheduler.ProcessEventDirectRunConfiguration.PROCESS_EVENT_EXECUTOR;
import static se.sundsvall.dept44.util.LogUtils.sanitizeForLogging;

/** Delivers an errand's rows right after the commit that wrote them, instead of waiting for the scheduled run. */
@Component
public class ProcessEventDirectRun {

	private static final Logger LOG = LoggerFactory.getLogger(ProcessEventDirectRun.class);

	private final ProcessEventRelay relay;
	private final TaskExecutor executor;
	private final ProcessEventDirectRunProperties properties;

	ProcessEventDirectRun(final ProcessEventRelay relay, @Qualifier(PROCESS_EVENT_EXECUTOR) final TaskExecutor executor, final ProcessEventDirectRunProperties properties) {
		this.relay = relay;
		this.executor = executor;
		this.properties = properties;
	}

	/** Hands the delivery of the errand's waiting rows to the thread pool. Call it once the rows are committed. */
	public void relayAfterCommit(final String errandId) {
		if (properties.enabled()) {
			executor.execute(() -> relayErrand(errandId));
		}
	}

	private void relayErrand(final String errandId) {
		RequestId.init();
		try {
			relay.relayErrand(errandId);
		} catch (final PwDrakelUnavailableException e) {
			LOG.warn("Direct run for errand {} did not reach pw-drakel; the scheduled run tries again: {}", sanitizeForLogging(errandId), e.getMessage());
		} catch (final RuntimeException e) {
			LOG.error("Direct run for errand {} failed; the scheduled run tries again", sanitizeForLogging(errandId), e);
		} finally {
			RequestId.reset();
		}
	}
}
