package io.github.brodymccoleman.chat.kafka;

import io.github.brodymccoleman.chat.delivery.MessagePublisher;
import io.github.brodymccoleman.chat.message.ChatMessage;
import io.github.brodymccoleman.chat.message.MessageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

@Component
public class MessageConsumer {

    private static final Logger log = LoggerFactory.getLogger(MessageConsumer.class);

    private final MessageService messageService;
    private final MessagePublisher messagePublisher;
    private final JsonMapper jsonMapper;

    public MessageConsumer(MessageService messageService, MessagePublisher messagePublisher, JsonMapper jsonMapper) {
        this.messageService = messageService;
        this.messagePublisher = messagePublisher;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(topics = KafkaConfig.TOPIC)
    public void onMessage(String payload) {
        ChatMessage message = jsonMapper.readValue(payload, ChatMessage.class);

        boolean inserted = messageService.saveIfAbsent(message);
        if (!inserted) {
            log.info("Message {} was already saved, delivering again", message.id());
        }

        messagePublisher.publish(message);
    }
}