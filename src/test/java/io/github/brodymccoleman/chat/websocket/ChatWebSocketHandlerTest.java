package io.github.brodymccoleman.chat.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.brodymccoleman.chat.kafka.MessageProducer;
import io.github.brodymccoleman.chat.message.ChatMessage;
import io.github.brodymccoleman.chat.message.ErrorResponse;
import io.github.brodymccoleman.chat.message.MessageService;
import io.github.brodymccoleman.chat.message.SendMessageRequest;
import io.github.brodymccoleman.chat.message.UuidV7;
import io.github.brodymccoleman.chat.presence.PresenceService;
import java.net.URI;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class ChatWebSocketHandlerTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Mock
    private SessionRegistry registry;

    @Mock
    private MessageService messageService;

    @Mock
    private MessageProducer messageProducer;

    @Mock
    private PresenceService presenceService;

    @Mock
    private WebSocketSession aliceSession;

    private ChatWebSocketHandler handler;

    @BeforeEach
    void setUp() {
        handler = new ChatWebSocketHandler(registry, messageService, messageProducer, presenceService, jsonMapper);
    }

    @Test
    void connectionWithUsernameIsRegisteredAndMarkedOnline() throws Exception {
        when(aliceSession.getUri()).thenReturn(new URI("ws://localhost/ws/chat?username=alice"));
        when(aliceSession.getAttributes()).thenReturn(new HashMap<>());

        handler.afterConnectionEstablished(aliceSession);

        verify(registry).register("alice", aliceSession);
        verify(presenceService).markOnline("alice");
    }

    @Test
    void connectionWithoutUsernameIsClosed() throws Exception {
        when(aliceSession.getUri()).thenReturn(new URI("ws://localhost/ws/chat"));

        handler.afterConnectionEstablished(aliceSession);

        verify(aliceSession).close(any(CloseStatus.class));
        verify(registry, never()).register(any(), any());
        verify(presenceService, never()).markOnline(any());
    }

    @Test
    void disconnectUnregistersAndMarksOffline() {
        givenAliceIsConnected();
        when(aliceSession.getId()).thenReturn("session-1");

        handler.afterConnectionClosed(aliceSession, CloseStatus.NORMAL);

        verify(registry).unregister("alice", "session-1");
        verify(presenceService).markOffline("alice");
    }

    @Test
    void validMessageIsSentToKafka() throws Exception {
        givenAliceIsConnected();
        ChatMessage created = new ChatMessage(UuidV7.generate(), "alice", "bob", "hi", Instant.now());
        when(messageService.create(eq("alice"), any(SendMessageRequest.class))).thenReturn(created);
        when(messageProducer.send(created)).thenReturn(CompletableFuture.completedFuture(null));

        handler.handleTextMessage(aliceSession, new TextMessage("{\"to\":\"bob\",\"text\":\"hi\"}"));

        verify(messageProducer).send(created);
    }

    @Test
    void kafkaFailureSendsErrorToSender() throws Exception {
        givenAliceIsConnected();
        ChatMessage created = new ChatMessage(UuidV7.generate(), "alice", "bob", "hi", Instant.now());
        when(messageService.create(eq("alice"), any(SendMessageRequest.class))).thenReturn(created);
        when(messageProducer.send(created)).thenReturn(CompletableFuture.failedFuture(new RuntimeException("Kafka down")));
        when(registry.find("alice")).thenReturn(Optional.of(aliceSession));

        handler.handleTextMessage(aliceSession, new TextMessage("{\"to\":\"bob\",\"text\":\"hi\"}"));

        ErrorResponse error = capturedPayload(aliceSession, ErrorResponse.class);
        assertThat(error.error()).isEqualTo("Message could not be sent, please retry");
    }

    @Test
    void invalidJsonReturnsErrorToSender() throws Exception {
        givenAliceIsConnected();
        when(registry.find("alice")).thenReturn(Optional.of(aliceSession));

        handler.handleTextMessage(aliceSession, new TextMessage("not json"));

        ErrorResponse error = capturedPayload(aliceSession, ErrorResponse.class);
        assertThat(error.error()).isEqualTo("Message must be valid JSON");
        verify(messageService, never()).create(any(), any());
        verify(messageProducer, never()).send(any());
    }

    @Test
    void blankTextReturnsErrorToSender() throws Exception {
        givenAliceIsConnected();
        when(registry.find("alice")).thenReturn(Optional.of(aliceSession));

        handler.handleTextMessage(aliceSession, new TextMessage("{\"to\":\"bob\",\"text\":\"   \"}"));

        ErrorResponse error = capturedPayload(aliceSession, ErrorResponse.class);
        assertThat(error.error()).isEqualTo("Message text is required");
        verify(messageService, never()).create(any(), any());
        verify(messageProducer, never()).send(any());
    }

    @Test
    void textOverLimitReturnsErrorToSender() throws Exception {
        givenAliceIsConnected();
        when(registry.find("alice")).thenReturn(Optional.of(aliceSession));
        String longText = "a".repeat(2_001);

        handler.handleTextMessage(aliceSession,
                new TextMessage("{\"to\":\"bob\",\"text\":\"" + longText + "\"}"));

        ErrorResponse error = capturedPayload(aliceSession, ErrorResponse.class);
        assertThat(error.error()).startsWith("Message text must be");
        verify(messageService, never()).create(any(), any());
        verify(messageProducer, never()).send(any());
    }

    private void givenAliceIsConnected() {
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("username", "alice");
        when(aliceSession.getAttributes()).thenReturn(attributes);
    }

    private <T> T capturedPayload(WebSocketSession session, Class<T> type) throws Exception {
        ArgumentCaptor<TextMessage> captor = ArgumentCaptor.forClass(TextMessage.class);
        verify(session).sendMessage(captor.capture());
        return jsonMapper.readValue(captor.getValue().getPayload(), type);
    }
}