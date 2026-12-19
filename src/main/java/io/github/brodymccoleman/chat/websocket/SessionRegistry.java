package io.github.brodymccoleman.chat.websocket;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

@Component
public class SessionRegistry {

    private static final int SEND_TIME_LIMIT_MS = 5_000;
    private static final int BUFFER_SIZE_LIMIT_BYTES = 64 * 1024;

    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

    public SessionRegistry(MeterRegistry meterRegistry) {
        Gauge.builder("chat.connections.active", sessions, Map::size)
                .description("WebSocket connections open on this instance")
                .register(meterRegistry);
    }

    public void register (String username, WebSocketSession session) {
        sessions.put(username,
                new ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, BUFFER_SIZE_LIMIT_BYTES));
    }

    public void unregister (String username, String sessionId) {
        sessions.computeIfPresent(username,
                (name, existing) -> existing.getId().equals(sessionId) ? null : existing);
    }

    public Optional<WebSocketSession> find (String username) {
        return Optional.ofNullable(sessions.get(username));
    }

    public Set<String> usernames() {
        return Set.copyOf(sessions.keySet());
    }

}
