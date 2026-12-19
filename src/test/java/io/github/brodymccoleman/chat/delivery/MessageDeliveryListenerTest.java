package io.github.brodymccoleman.chat.delivery;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.brodymccoleman.chat.message.ChatMessage;
import io.github.brodymccoleman.chat.message.UuidV7;
import io.github.brodymccoleman.chat.websocket.SessionRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.data.redis.connection.Message;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.json.JsonMapper;
import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class MessageDeliveryListenerTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Mock
    private SessionRegistry registry;

    @Mock
    private WebSocketSession aliceSession;

    @Mock
    private WebSocketSession bobSession;

    private MessageDeliveryListener listener;

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

    @BeforeEach
    void setUp() {
        listener = new MessageDeliveryListener(registry, jsonMapper, meterRegistry);
    }

    @Test
    void deliversToRecipientAndSenderConnectedToThisInstance() throws Exception {
        when(registry.find("bob")).thenReturn(Optional.of(bobSession));
        when(registry.find("alice")).thenReturn(Optional.of(aliceSession));

        listener.onMessage(redisMessage("alice", "bob"), null);

        verify(bobSession).sendMessage(any(TextMessage.class));
        verify(aliceSession).sendMessage(any(TextMessage.class));
        assertThat(meterRegistry.get("chat.message.delivery.latency").timer().count()).isEqualTo(2);
    }

    @Test
    void ignoresUsersConnectedToOtherInstances() throws Exception {
        listener.onMessage(redisMessage("alice", "bob"), null);

        verify(bobSession, never()).sendMessage(any());
        verify(aliceSession, never()).sendMessage(any());
        assertThat(meterRegistry.get("chat.message.delivery.latency").timer().count()).isZero();
    }

    private Message redisMessage(String from, String to) {
        ChatMessage chatMessage = new ChatMessage(UuidV7.generate(), from, to, "hi", Instant.now());
        byte[] channel = MessagePublisher.CHANNEL.getBytes(StandardCharsets.UTF_8);
        byte[] body = jsonMapper.writeValueAsBytes(chatMessage);
        return new DefaultMessage(channel, body);
    }
}