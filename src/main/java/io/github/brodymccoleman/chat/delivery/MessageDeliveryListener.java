package io.github.brodymccoleman.chat.delivery;

import io.github.brodymccoleman.chat.message.ChatMessage;
import io.github.brodymccoleman.chat.websocket.SessionRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import tools.jackson.databind.json.JsonMapper;

@Component
public class MessageDeliveryListener implements MessageListener {

    private static final Logger log = LoggerFactory.getLogger(MessageDeliveryListener.class);

    private final SessionRegistry registry;
    private final JsonMapper jsonMapper;
    private final Timer deliveryLatency;

    public MessageDeliveryListener(SessionRegistry registry, JsonMapper jsonMapper, MeterRegistry meterRegistry) {
        this.registry = registry;
        this.jsonMapper = jsonMapper;
        this.deliveryLatency = Timer.builder("chat.message.delivery.latency")
                .description("Time from message creation to WebSocket delivery")
                .publishPercentileHistogram()
                .register(meterRegistry);
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String json = new String(message.getBody(), StandardCharsets.UTF_8);
        ChatMessage chatMessage = jsonMapper.readValue(json, ChatMessage.class);
        TextMessage outgoing = new TextMessage(json);

        deliverLocally(chatMessage.to(), outgoing, chatMessage.sentAt());
        if (!chatMessage.from().equals(chatMessage.to())) {
            deliverLocally(chatMessage.from(), outgoing, chatMessage.sentAt());
        }
    }

    private void deliverLocally(String username, TextMessage outgoing, Instant sentAt) {
        registry.find(username).ifPresent(session -> {
            try {
                session.sendMessage(outgoing);
                deliveryLatency.record(Duration.between(sentAt, Instant.now()));
            } catch (IOException e) {
                log.warn("Failed to deliver message to {}", username, e);
            }
        });
    }
}