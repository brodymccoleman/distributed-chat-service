package io.github.brodymccoleman.chat.message;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MessageRepository extends JpaRepository<MessageEntity, UUID> {

    List<MessageEntity> findByConversationIdOrderByIdAsc(String conversationId, Limit limit);

    List<MessageEntity> findByConversationIdAndIdGreaterThanOrderByIdAsc(
            String conversationId, UUID after, Limit limit);

    List<MessageEntity> findByRecipientAndIdGreaterThanOrderByIdAsc(String recipient, UUID after, Limit limit);

    @Modifying
    @Query(value = """
        INSERT INTO messages (id, conversation_id, sender, recipient, text, sent_at)
        VALUES (:id, :conversationId, :sender, :recipient, :text, :sentAt)
        ON CONFLICT (id) DO NOTHING
        """, nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id,
                       @Param("conversationId") String conversationId,
                       @Param("sender") String sender,
                       @Param("recipient") String recipient,
                       @Param("text") String text,
                       @Param("sentAt") Instant sentAt);
}