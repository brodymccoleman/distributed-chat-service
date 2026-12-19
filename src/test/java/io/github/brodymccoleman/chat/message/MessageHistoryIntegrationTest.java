package io.github.brodymccoleman.chat.message;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.brodymccoleman.chat.TestcontainersConfiguration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MessageHistoryIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MessageService messageService;

    @Autowired
    private MessageRepository repository;

    @Autowired
    private JsonMapper jsonMapper;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    @Test
    void returnsOnlyThisConversationInSendOrder() throws Exception {
        messageService.save("alice", new SendMessageRequest("bob", "first"));
        messageService.save("bob", new SendMessageRequest("alice", "second"));
        messageService.save("alice", new SendMessageRequest("carol", "different conversation"));

        mockMvc.perform(get("/api/messages").param("user", "alice").param("with", "bob"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[0].text").value("first"))
                .andExpect(jsonPath("$.messages[1].text").value("second"))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void paginatesWithCursorUntilNoMessagesRemain() throws Exception {
        for (int i = 1; i <= 5; i++) {
            messageService.save("alice", new SendMessageRequest("bob", "message " + i));
        }

        UUID cursor = fetchPage(null, "message 1", "message 2");
        cursor = fetchPage(cursor, "message 3", "message 4");

        mockMvc.perform(get("/api/messages")
                        .param("user", "alice").param("with", "bob")
                        .param("limit", "2").param("after", cursor.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(1))
                .andExpect(jsonPath("$.messages[0].text").value("message 5"))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void rejectsLimitOutsideAllowedRange() throws Exception {
        mockMvc.perform(get("/api/messages")
                        .param("user", "alice").param("with", "bob").param("limit", "0"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidUsername() throws Exception {
        mockMvc.perform(get("/api/messages").param("user", "alice:evil").param("with", "bob"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void syncReturnsOnlyMessagesSentToUserAfterCursor() throws Exception {
        ChatMessage lastSeen = messageService.save("alice", new SendMessageRequest("bob", "already seen"));
        messageService.save("alice", new SendMessageRequest("bob", "missed one"));
        messageService.save("carol", new SendMessageRequest("bob", "missed two"));
        messageService.save("bob", new SendMessageRequest("alice", "sent by bob, not to him"));

        mockMvc.perform(get("/api/messages/sync")
                        .param("user", "bob")
                        .param("after", lastSeen.id().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[0].text").value("missed one"))
                .andExpect(jsonPath("$.messages[1].text").value("missed two"))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void syncRequiresCursor() throws Exception {
        mockMvc.perform(get("/api/messages/sync").param("user", "bob"))
                .andExpect(status().isBadRequest());
    }

    private UUID fetchPage(UUID after, String expectedFirst, String expectedSecond) throws Exception {
        var request = get("/api/messages").param("user", "alice").param("with", "bob").param("limit", "2");
        if (after != null) {
            request = request.param("after", after.toString());
        }

        String body = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[0].text").value(expectedFirst))
                .andExpect(jsonPath("$.messages[1].text").value(expectedSecond))
                .andReturn().getResponse().getContentAsString();

        return jsonMapper.readValue(body, MessagePage.class).nextCursor();
    }
}