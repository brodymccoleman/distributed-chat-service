package io.github.brodymccoleman.chat.delivery;

import io.github.brodymccoleman.chat.message.ChatMessage;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class MessagePublisher {

    public static final String CHANNEL = "chat.messages";

    private final StringRedisTemplate redis;
    private final JsonMapper jsonMapper;

    public MessagePublisher(StringRedisTemplate redis, JsonMapper jsonMapper) {
        this.redis = redis;
        this.jsonMapper = jsonMapper;
    }

    public void publish(ChatMessage message) {
        redis.convertAndSend(CHANNEL, jsonMapper.writeValueAsString(message));
    }
}