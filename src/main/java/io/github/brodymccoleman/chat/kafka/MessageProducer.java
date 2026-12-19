package io.github.brodymccoleman.chat.kafka;

import io.github.brodymccoleman.chat.message.ChatMessage;
import io.github.brodymccoleman.chat.message.ConversationIds;
import java.util.concurrent.CompletableFuture;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class MessageProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final JsonMapper jsonMapper;

    public MessageProducer(KafkaTemplate<String, String> kafkaTemplate, JsonMapper jsonMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.jsonMapper = jsonMapper;
    }

    public CompletableFuture<SendResult<String, String>> send(ChatMessage message) {
        String key = ConversationIds.directMessage(message.from(), message.to());
        return kafkaTemplate.send(KafkaConfig.TOPIC, key, jsonMapper.writeValueAsString(message));
    }
}