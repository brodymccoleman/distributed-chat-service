package io.github.brodymccoleman.chat.message;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "messages")
public class MessageEntity implements  Persistable<UUID>{

    @Id
    private UUID id;

    @Column(name = "conversation_id", nullable = false)
    private String conversationId;

    @Column(nullable = false)
    private String sender;

    @Column(nullable = false)
    private String recipient;

    @Column(nullable = false, length = 2000)
    private String text;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    @Transient
    private boolean isNew = true;

    protected MessageEntity() {
    }

    public MessageEntity(UUID id, String conversationId, String sender, String recipient, String text, Instant sentAt) {
        this.id = id;
        this.conversationId = conversationId;
        this.sender = sender;
        this.recipient = recipient;
        this.text = text;
        this.sentAt = sentAt;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }

    public String getConversationId() {
        return conversationId;
    }

    public String getSender() {
        return sender;
    }

    public String getRecipient() {
        return recipient;
    }

    public String getText() {
        return text;
    }

    public Instant getSentAt() {
        return sentAt;
    }

    public ChatMessage toChatMessage() {
        return new ChatMessage(id, sender, recipient, text, sentAt);
    }
}
