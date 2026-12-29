package se.sundsvall.caremanagement.conversation.service;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.sundsvall.caremanagement.conversation.integration.db.MessageReadReceiptRepository;
import se.sundsvall.caremanagement.conversation.integration.db.MessageRepository;
import se.sundsvall.caremanagement.conversation.integration.db.model.MessageEntity;
import se.sundsvall.caremanagement.conversation.spi.Direction;
import se.sundsvall.caremanagement.shared.ErrandAccessGuard;
import se.sundsvall.dept44.problem.Problem;
import se.sundsvall.dept44.support.Identifier;

import static java.time.OffsetDateTime.now;
import static java.time.ZoneId.systemDefault;
import static java.time.ZoneOffset.UTC;
import static java.time.temporal.ChronoUnit.MILLIS;
import static java.util.UUID.randomUUID;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static se.sundsvall.dept44.support.Identifier.Type.AD_ACCOUNT;
import static se.sundsvall.dept44.support.Identifier.Type.PARTY_ID;

@Service
@Transactional
public class MessageReadService {

	private static final String MESSAGES_NOT_FOUND_MESSAGE = "Message ids %s were not found on errand '%s'";

	private final ErrandAccessGuard errandGuard;
	private final MessageRepository messageRepository;
	private final MessageReadReceiptRepository receiptRepository;

	MessageReadService(final ErrandAccessGuard errandGuard, final MessageRepository messageRepository, final MessageReadReceiptRepository receiptRepository) {
		this.errandGuard = errandGuard;
		this.messageRepository = messageRepository;
		this.receiptRepository = receiptRepository;
	}

	@Transactional(readOnly = true)
	public long unreadCount(final String municipalityId, final String namespace, final String errandId, final Identifier caller) {
		errandGuard.verifyExistingErrand(municipalityId, namespace, errandId);
		final var side = resolveCallerSide(caller);
		return receiptRepository.countUnread(errandId, side.opposite().name(), side.role());
	}

	public void markRead(final String municipalityId, final String namespace, final String errandId, final Identifier caller, final List<String> messageIds) {
		errandGuard.verifyExistingErrand(municipalityId, namespace, errandId);
		final var side = resolveCallerSide(caller);
		final var readBy = caller.getValue();
		final var distinctIds = messageIds.stream().distinct().toList();
		final var messages = messageRepository.findByErrandIdAndIdIn(errandId, distinctIds);

		if (messages.size() != distinctIds.size()) {
			final var found = messages.stream().map(MessageEntity::getId).toList();
			final var missing = distinctIds.stream().filter(id -> !found.contains(id)).toList();
			throw Problem.valueOf(NOT_FOUND, MESSAGES_NOT_FOUND_MESSAGE.formatted(missing, errandId));
		}

		final var addressedToReader = messages.stream()
			.filter(message -> side.opposite().name().equals(message.getDirection()))
			.map(MessageEntity::getId)
			.toList();
		if (addressedToReader.isEmpty()) {
			return;
		}

		// UTC, to match the entity's NORMALIZE time zone storage, which the native insert bypasses.
		final var readAt = now(systemDefault()).truncatedTo(MILLIS).withOffsetSameInstant(UTC).toLocalDateTime();
		final var alreadyRead = receiptRepository.findReadMessageIds(side.role(), addressedToReader);
		addressedToReader.stream()
			.filter(id -> !alreadyRead.contains(id))
			.forEach(id -> receiptRepository.insertIgnore(randomUUID().toString(), id, side.role(), readBy, readAt));
	}

	private static Direction resolveCallerSide(final Identifier caller) {
		final var type = caller.getType();
		if (type == AD_ACCOUNT) {
			return Direction.OUTBOUND;
		}
		if (type == PARTY_ID) {
			return Direction.INBOUND;
		}
		throw Problem.valueOf(BAD_REQUEST, "Cannot determine conversation side from header '" + Identifier.HEADER_NAME
			+ "' — expected type=adAccount (caseworker) or type=partyId (applicant)");
	}
}
