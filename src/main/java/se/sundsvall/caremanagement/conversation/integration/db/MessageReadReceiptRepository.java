package se.sundsvall.caremanagement.conversation.integration.db;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import se.sundsvall.caremanagement.conversation.integration.db.model.MessageReadReceiptEntity;

@CircuitBreaker(name = "messageReadReceiptRepository")
public interface MessageReadReceiptRepository extends JpaRepository<MessageReadReceiptEntity, String> {

	// INSERT IGNORE: a concurrent mark-as-read of the same message and side is a no-op, not a unique-key error.
	@Modifying
	@Query(value = """
		insert ignore into message_read_receipt (id, message_id, reader_side, read_by, read_at)
		values (:id, :messageId, :readerSide, :readBy, :readAt)
		""", nativeQuery = true)
	void insertIgnore(@Param("id") String id, @Param("messageId") String messageId, @Param("readerSide") String readerSide, @Param("readBy") String readBy, @Param("readAt") LocalDateTime readAt);

	@Query("""
		select count(m) from MessageEntity m
		where m.errandId = :errandId
		  and m.direction = :direction
		  and not exists (
		    select 1 from MessageReadReceiptEntity r
		    where r.messageId = m.id and r.readerSide = :readerSide
		  )
		""")
	long countUnread(@Param("errandId") String errandId, @Param("direction") String direction, @Param("readerSide") String readerSide);

	@Query("""
		select r.messageId from MessageReadReceiptEntity r
		where r.readerSide = :readerSide and r.messageId in :messageIds
		""")
	List<String> findReadMessageIds(@Param("readerSide") String readerSide, @Param("messageIds") List<String> messageIds);
}
