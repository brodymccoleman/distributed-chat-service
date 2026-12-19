package io.github.brodymccoleman.chat.message;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import org.aspectj.bridge.Message;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MessageService {

    private final MessageRepository repository;

    public MessageService (MessageRepository repository) {
        this.repository = repository;
    }

    public ChatMessage create(String from, SendMessageRequest request) {
        return new ChatMessage(
                UuidV7.generate(),
                from,
                request.to(),
                request.text(),
                Instant.now().truncatedTo(ChronoUnit.MICROS));
    }

    @Transactional
    public boolean saveIfAbsent(ChatMessage message) {
        int inserted = repository.insertIfAbsent(
                message.id(),
                ConversationIds.directMessage(message.from(), message.to()),
                message.from(),
                message.to(),
                message.text(),
                message.sentAt());
        return inserted == 1;
    }

    @Transactional
    public ChatMessage save(String from, SendMessageRequest request) {
        ChatMessage message = create(from, request);
        saveIfAbsent(message);
        return message;
    }

    @Transactional(readOnly = true)
    public MessagePage history(String user, String otherUser, UUID after, int limit) {
        String conversationId = ConversationIds.directMessage(user, otherUser);
        Limit fetchLimit = Limit.of(limit + 1);

        List<MessageEntity> rows = after == null
                ? repository.findByConversationIdOrderByIdAsc(conversationId, fetchLimit)
                : repository.findByConversationIdAndIdGreaterThanOrderByIdAsc(conversationId, after, fetchLimit);

        return toPage(rows, limit);
    }

    @Transactional(readOnly = true)
    public MessagePage missedMessages(String user, UUID after, int limit) {
        List<MessageEntity> rows = repository.findByRecipientAndIdGreaterThanOrderByIdAsc(
                user, after, Limit.of(limit + 1));
        return toPage(rows, limit);
    }

    private static MessagePage toPage(List<MessageEntity> rows, int limit) {
        boolean hasMore = rows.size() > limit;
        List<ChatMessage> messages = rows.stream()
                .limit(limit)
                .map(MessageEntity::toChatMessage)
                .toList();
        UUID nextCursor = hasMore ? messages.getLast().id() : null;
        return new MessagePage(messages, nextCursor);
    }
}
