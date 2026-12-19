package io.github.brodymccoleman.chat.kafka;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.brodymccoleman.chat.delivery.MessagePublisher;
import io.github.brodymccoleman.chat.message.ChatMessage;
import io.github.brodymccoleman.chat.message.MessageService;
import io.github.brodymccoleman.chat.message.UuidV7;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class MessageConsumerTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Mock
    private MessageService messageService;

    @Mock
    private MessagePublisher messagePublisher;

    private MessageConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new MessageConsumer(messageService, messagePublisher, jsonMapper);
    }

    @Test
    void newMessageIsSavedThenPublished() {
        ChatMessage message = new ChatMessage(UuidV7.generate(), "alice", "bob", "hi", Instant.now());
        when(messageService.saveIfAbsent(message)).thenReturn(true);

        consumer.onMessage(jsonMapper.writeValueAsString(message));

        verify(messagePublisher).publish(message);
    }

    @Test
    void duplicateMessageIsStillPublished() {
        ChatMessage message = new ChatMessage(UuidV7.generate(), "alice", "bob", "hi", Instant.now());
        when(messageService.saveIfAbsent(message)).thenReturn(false);

        consumer.onMessage(jsonMapper.writeValueAsString(message));

        verify(messagePublisher).publish(message);
    }
}