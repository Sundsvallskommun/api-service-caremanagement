package se.sundsvall.caremanagement.types.financialassistance.service.event;

import java.sql.SQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import se.sundsvall.caremanagement.core.service.event.ErrandCreated;
import se.sundsvall.caremanagement.types.financialassistance.service.event.FinancialAssistanceErrandCreatedProcessor.Outcome;

@Component
class FinancialAssistanceErrandCreatedListener {

	private static final Logger LOG = LoggerFactory.getLogger(FinancialAssistanceErrandCreatedListener.class);

	// MariaDB's "Record has changed since last read": the classification races the applicant-name sync on the errand
	// row, and a fresh attempt reads the row after that write.
	private static final int ER_CHECKREAD = 1020;
	private static final int MAX_ATTEMPTS = 4;

	private final FinancialAssistanceErrandCreatedProcessor processor;

	FinancialAssistanceErrandCreatedListener(final FinancialAssistanceErrandCreatedProcessor processor) {
		this.processor = processor;
	}

	@ApplicationModuleListener
	void classifyAndStartProcess(final ErrandCreated event) {
		if (assignAndClassifyWithRetry(event) == Outcome.PROCEED) {
			// Outside the retry, so the process can never be started twice.
			processor.startProcess(event);
		}
	}

	private Outcome assignAndClassifyWithRetry(final ErrandCreated event) {
		for (var attempt = 1;; attempt++) {
			try {
				return processor.assignAndClassify(event);
			} catch (final DataAccessException e) {
				if (attempt >= MAX_ATTEMPTS || !isSnapshotConflict(e)) {
					throw e;
				}
				LOG.info("financial assistance errand {} create classification hit a transient row conflict (attempt {}/{}); retrying",
					event.errandId(), attempt, MAX_ATTEMPTS);
			}
		}
	}

	private static boolean isSnapshotConflict(final Throwable throwable) {
		for (var cause = throwable; cause != null; cause = cause.getCause()) {
			if (cause instanceof final SQLException sqlException && sqlException.getErrorCode() == ER_CHECKREAD) {
				return true;
			}
		}
		return false;
	}
}
