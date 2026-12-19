package io.github.brodymccoleman.chat.presence;

import io.github.brodymccoleman.chat.websocket.SessionRegistry;
import java.time.Duration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

@Service
public class PresenceService {

    private static final Duration TTL = Duration.ofSeconds(60);
    private static final String KEY_PREFIX = "presence:";

    private final StringRedisTemplate redis;
    private final SessionRegistry registry;
    private final String instanceId;

    public PresenceService(StringRedisTemplate redis, SessionRegistry registry) {
        this.redis = redis;
        this.registry = registry;
        this.instanceId = System.getenv().getOrDefault("HOSTNAME", "local");
    }

    public void markOnline(String username) {
        redis.opsForValue().set(KEY_PREFIX + username, instanceId, TTL);
    }

    public void markOffline(String username) {
        redis.delete(KEY_PREFIX + username);
    }

    public boolean isOnline(String username) {
        return Boolean.TRUE.equals(redis.hasKey(KEY_PREFIX + username));
    }

    @Scheduled(fixedRate = 30_000)
    public void refreshLocalUsers() {
        for (String username : registry.usernames()) {
            markOnline(username);
        }
    }
}