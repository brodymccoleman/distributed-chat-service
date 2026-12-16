package io.github.brodymccoleman.chat.health;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;

public class HealthControllerTest {
    private final HealthController controller = new HealthController();

    @Test
    void healthReturnsUpStatus() {
        HealthResponse response = controller.health();
        assertThat(response.status()).isEqualTo("Up");
        assertThat(response.service()).isEqualTo("distributed-chat-service");
    }
}
