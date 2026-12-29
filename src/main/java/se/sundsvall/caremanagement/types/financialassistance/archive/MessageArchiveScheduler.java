package se.sundsvall.caremanagement.types.financialassistance.archive;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Component;
import se.sundsvall.dept44.scheduling.Dept44Scheduled;

@Component
@EnableConfigurationProperties(MessageArchiveProperties.class)
class MessageArchiveScheduler {

	private final MessageArchiveService messageArchiveService;

	MessageArchiveScheduler(final MessageArchiveService messageArchiveService) {
		this.messageArchiveService = messageArchiveService;
	}

	@Dept44Scheduled(cron = "${scheduler.message-archive.cron}",
		name = "${scheduler.message-archive.name}",
		lockAtMostFor = "${scheduler.message-archive.shedlock-lock-at-most-for}",
		maximumExecutionTime = "${scheduler.message-archive.maximum-execution-time}")
	void archiveClosedErrandConversations() {
		messageArchiveService.archiveClosedErrands();
	}
}
