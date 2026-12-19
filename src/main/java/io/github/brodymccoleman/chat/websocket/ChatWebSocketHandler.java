package io.github.brodymccoleman.chat.websocket;

import io.github.brodymccoleman.chat.kafka.MessageProducer;
import io.github.brodymccoleman.chat.message.ChatMessage;
import io.github.brodymccoleman.chat.message.ErrorResponse;
import io.github.brodymccoleman.chat.message.MessageService;
import io.github.brodymccoleman.chat.message.SendMessageRequest;
import io.github.brodymccoleman.chat.message.Usernames;
import io.github.brodymccoleman.chat.presence.PresenceService;
import java.io.IOException;
import java.net.URI;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(ChatWebSocketHandler.class);
    private static final String USERNAME_ATTRIBUTE = "username";
    private static final int MAX_TEXT_LENGTH = 2_000;

    private final SessionRegistry registry;
    private final MessageService messageService;
    private final MessageProducer messageProducer;
    private final PresenceService presenceService;
    private final JsonMapper jsonMapper;

    public ChatWebSocketHandler(SessionRegistry registry, MessageService messageService,
                                MessageProducer messageProducer, PresenceService presenceService,
                                JsonMapper jsonMapper) {
        this.registry = registry;
        this.messageService = messageService;
        this.messageProducer = messageProducer;
        this.presenceService = presenceService;
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String username = extractUsername(session);
        if (!Usernames.isValid(username)) {
            session.close(CloseStatus.POLICY_VIOLATION.withReason("username must be 1 to 50 letters, digits, _ or -"));
            return;
        }
        session.getAttributes().put(USERNAME_ATTRIBUTE, username);
        registry.register(username, session);
        presenceService.markOnline(username);
        log.info("{} connected", username);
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

        ChatMessage chatMessage = messageService.create(from, request);
        messageProducer.send(chatMessage).whenComplete((result, error) -> {
            if (error != null) {
                log.error("Kafka rejected message {}", chatMessage.id(), error);
                sendError(from, "Message could not be sent, please retry");
            }
        });
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String username = (String) session.getAttributes().get(USERNAME_ATTRIBUTE);
        if (username != null) {
            registry.unregister(username, session.getId());
            presenceService.markOffline(username);
            log.info("{} disconnected", username);
        }
    }

    private static String validate(SendMessageRequest request) {
        if (request == null || request.to() == null || request.to().isBlank()) {
            return "Recipient is required";
        }
        if (!Usernames.isValid(request.to())) {
            return "Recipient is not a valid username";
        }
        if (request.text() == null || request.text().isBlank()) {
            return "Message text is required";
        }
        if (request.text().length() > MAX_TEXT_LENGTH) {
            return "Message text must be " + MAX_TEXT_LENGTH + " characters or fewer";
        }
        return null;
    }

    private void sendError(String username, String error) {
        Optional<WebSocketSession> sender = registry.find(username);
        if (sender.isPresent()) {
            try {
                sender.get().sendMessage(new TextMessage(jsonMapper.writeValueAsString(new ErrorResponse(error))));
            } catch (IOException e) {
                log.warn("Failed to send error to {}", username, e);
            }
        }
    }

    private static String extractUsername(WebSocketSession session) {
        URI uri = session.getUri();
        if (uri == null) {
            return null;
        }
        return UriComponentsBuilder.fromUri(uri).build().getQueryParams().getFirst("username");
    }
}