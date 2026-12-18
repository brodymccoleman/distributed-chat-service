package io.github.brodymccoleman.chat.websocket;

import io.github.brodymccoleman.chat.message.ChatMessage;
import io.github.brodymccoleman.chat.message.SendMessageRequest;
import io.github.brodymccoleman.chat.message.UuidV7;
import io.github.brodymccoleman.chat.message.ErrorResponse;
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
import tools.jackson.core.JacksonException;

@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {

    private static final String USERNAME_ATTRIBUTE = "username";
    private static final int MAX_TEXT_LENGTH = 2_000;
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

        SendMessageRequest request;
        try {
            request = jsonMapper.readValue(message.getPayload(), SendMessageRequest.class);
        } catch (JacksonException e) {
            sendError(from, "Message must be valid JSON");
            return;
        }

        String validationError = validate(request);
        if (validationError != null) {
            sendError(from, validationError);
            return;
        }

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

    private static String validate (SendMessageRequest request) {
        if (request == null || request.to() == null || request.to().isBlank()) {
            return "Recipient is required";
        }
        else if (request.text() == null || request.text().isBlank()) {
            return "Message text is required";
        }
        else if (request.text().length() > MAX_TEXT_LENGTH) {
            return "Message text must be " + MAX_TEXT_LENGTH + " characters or fewer";
        }

        return null;
    }

    private void sendError (String username, String error) throws Exception {
        Optional<WebSocketSession> sender = registry.find(username);
        if (sender.isPresent()) {
            sender.get().sendMessage(new TextMessage(jsonMapper.writeValueAsString(new ErrorResponse(error))));
        }
    }
}
