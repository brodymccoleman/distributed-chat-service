package io.github.brodymccoleman.chat.message;

import java.time.Instant;
import java.util.UUID;

public record ChatMessage(UUID id, String from, String to, String text, Instant sentAt) { }
