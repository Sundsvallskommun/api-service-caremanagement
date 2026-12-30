package se.sundsvall.caremanagement.types.financialassistance.service.event;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import se.sundsvall.dept44.scheduling.Dept44Scheduled;

@Component
class FinancialAssistanceProcessStartRetryScheduler {

	private static final Logger LOG = LoggerFactory.getLogger(FinancialAssistanceProcessStartRetryScheduler.class);

	private final FinancialAssistanceProcessStartRetryWorker worker;

	FinancialAssistanceProcessStartRetryScheduler(final FinancialAssistanceProcessStartRetryWorker worker) {
		this.worker = worker;
	}

	@Dept44Scheduled(cron = "${scheduler.process-start-retry.cron}",
		name = "${scheduler.process-start-retry.name}",
		lockAtMostFor = "${scheduler.process-start-retry.shedlock-lock-at-most-for}",
		maximumExecutionTime = "${scheduler.process-start-retry.maximum-execution-time}")
	void retryProcessStarts() {
		final var result = worker.retryUnstarted();
		if (result.candidates() > 0 || result.agedOut() > 0) {
			LOG.info("Process start retry: {} errand(s) without a process, {} started, {} already requested, {} held for manual review, {} failed; {} aged out",
				result.candidates(), result.started(), result.alreadyRequested(), result.held(), result.failed(), result.agedOut());
		}
	}
}
