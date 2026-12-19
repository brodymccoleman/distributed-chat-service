package io.github.brodymccoleman.chat.message;

import java.util.List;
import java.util.UUID;

public record MessagePage(List<ChatMessage> messages, UUID nextCursor) {}