package io.github.brodymccoleman.chat.websocket;

import io.github.brodymccoleman.chat.message.ChatMessage;
import io.github.brodymccoleman.chat.message.SendMessageRequest;
import io.github.brodymccoleman.chat.message.UuidV7;
import java.net.URI;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.json.JsonMapper;

@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {

    private static final String USERNAME_ATTRIBUTE = "username";

    private final SessionRegistry registry;
    private final JsonMapper jsonMapper;

    public ChatWebSocketHandler(SessionRegistry registry, JsonMapper jsonMapper) {
        this.registry = registry;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String username =  extractUsername(session);
        if (username == null || username.isBlank()) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("Username is Required"));
            return;
        }

        session.getAttributes().put(USERNAME_ATTRIBUTE, username);
        registry.register(username, session);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String from = (String) session.getAttributes().get(USERNAME_ATTRIBUTE);
        SendMessageRequest request = jsonMapper.readValue(message.getPayload(), SendMessageRequest.class);

        ChatMessage chatMessage = new ChatMessage(UuidV7.generate(), from, request.to(), request.text(), Instant.now());
        TextMessage outGoing = new TextMessage(jsonMapper.writeValueAsString((chatMessage)));

        Optional<WebSocketSession> recipient = registry.find((request.to()));
        if (recipient.isPresent()) {
            recipient.get().sendMessage(outGoing);
        }

        Optional<WebSocketSession> sender = registry.find(from);
        if (sender.isPresent()) {
            sender.get().sendMessage(outGoing);
        }
    }

    @Override
    public void afterConnectionClosed (WebSocketSession session, CloseStatus status) {
        String username = (String) session.getAttributes().get(USERNAME_ATTRIBUTE);
        if (username != null) {
            registry.unregister(username, session.getId());
        }
    }

    public static String extractUsername(WebSocketSession session) {
        URI uri = session.getUri();
        if (uri == null) {
            return null;
        }

        return UriComponentsBuilder.fromUri(uri).build().getQueryParams().getFirst("username");
    }
}
