package io.github.brodymccoleman.chat.kafka;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.brodymccoleman.chat.TestcontainersConfiguration;
import io.github.brodymccoleman.chat.message.ChatMessage;
import io.github.brodymccoleman.chat.message.MessageRepository;
import io.github.brodymccoleman.chat.message.MessageService;
import io.github.brodymccoleman.chat.message.SendMessageRequest;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class MessagePipelineIntegrationTest {

    @Autowired
    private MessageProducer producer;

    @Autowired
    private MessageService messageService;

    @Autowired
    private MessageRepository repository;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    @Test
    void saveIfAbsentInsertsOnlyOnce() {
        ChatMessage message = messageService.create("alice", new SendMessageRequest("bob", "hello"));

        assertThat(messageService.saveIfAbsent(message)).isTrue();
        assertThat(messageService.saveIfAbsent(message)).isFalse();
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void messageSentToKafkaIsSavedByConsumer() throws Exception {
        ChatMessage message = messageService.create("alice", new SendMessageRequest("bob", "via kafka"));

        producer.send(message).get(10, TimeUnit.SECONDS);

        waitUntil(() -> repository.existsById(message.id()));
    }

    private void waitUntil(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 30_000;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) {
                throw new AssertionError("Condition not met within 30 seconds");
            }
            Thread.sleep(200);
        }
    }
}