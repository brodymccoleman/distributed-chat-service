package io.github.brodymccoleman.chat.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.brodymccoleman.chat.message.ChatMessage;
import io.github.brodymccoleman.chat.message.ErrorResponse;
import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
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
    private WebSocketSession aliceSession;

    @Mock
    private WebSocketSession bobSession;

    private ChatWebSocketHandler handler;

    @BeforeEach
    void setUp() {
        handler = new ChatWebSocketHandler(registry, jsonMapper);
    }

    @Test
    void connectionWithUsernameIsRegistered() throws Exception {
        when(aliceSession.getUri()).thenReturn(new URI("ws://localhost/ws/chat?username=alice"));
        when(aliceSession.getAttributes()).thenReturn(new HashMap<>());

        handler.afterConnectionEstablished(aliceSession);

        verify(registry).register("alice", aliceSession);
    }

    @Test
    void connectionWithoutUsernameIsClosed() throws Exception {
        when(aliceSession.getUri()).thenReturn(new URI("ws://localhost/ws/chat"));

        handler.afterConnectionEstablished(aliceSession);

        verify(aliceSession).close(any(CloseStatus.class));
        verify(registry, never()).register(any(), any());
    }

    @Test
    void messageIsDeliveredToRecipientAndEchoedToSender() throws Exception {
        givenAliceIsConnected();
        when(registry.find("bob")).thenReturn(Optional.of(bobSession));
        when(registry.find("alice")).thenReturn(Optional.of(aliceSession));

        handler.handleTextMessage(aliceSession, new TextMessage("{\"to\":\"bob\",\"text\":\"hi\"}"));

        ChatMessage delivered = capturedPayload(bobSession, ChatMessage.class);
        assertThat(delivered.from()).isEqualTo("alice");
        assertThat(delivered.to()).isEqualTo("bob");
        assertThat(delivered.text()).isEqualTo("hi");
        assertThat(delivered.id().version()).isEqualTo(7);
        assertThat(delivered.sentAt()).isNotNull();

        ChatMessage echoed = capturedPayload(aliceSession, ChatMessage.class);
        assertThat(echoed.id()).isEqualTo(delivered.id());
    }

    @Test
    void invalidJsonReturnsErrorToSender() throws Exception {
        givenAliceIsConnected();
        when(registry.find("alice")).thenReturn(Optional.of(aliceSession));

        handler.handleTextMessage(aliceSession, new TextMessage("not json"));

        ErrorResponse error = capturedPayload(aliceSession, ErrorResponse.class);
        assertThat(error.error()).isEqualTo("Message must be valid JSON");
        verify(bobSession, never()).sendMessage(any());
    }

    @Test
    void blankTextReturnsErrorToSender() throws Exception {
        givenAliceIsConnected();
        when(registry.find("alice")).thenReturn(Optional.of(aliceSession));

        handler.handleTextMessage(aliceSession, new TextMessage("{\"to\":\"bob\",\"text\":\"   \"}"));

        ErrorResponse error = capturedPayload(aliceSession, ErrorResponse.class);
        assertThat(error.error()).isEqualTo("Message text is required");
        verify(bobSession, never()).sendMessage(any());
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
        verify(bobSession, never()).sendMessage(any());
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
