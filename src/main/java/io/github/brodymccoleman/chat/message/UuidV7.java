package io.github.brodymccoleman.chat.message;

import java.security.SecureRandom;
import java.util.UUID;

public final class UuidV7 {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_COUNTER = 0xFFF;

    private static long lastMillis = -1;
    private static int counter;

    private UuidV7() {
    }

    public static synchronized UUID generate() {
        long now = System.currentTimeMillis();
        if (now > lastMillis) {
            lastMillis = now;
            counter = RANDOM.nextInt(MAX_COUNTER / 2);
        } else {
            counter++;
            if (counter > MAX_COUNTER) {
                lastMillis++;
                counter = 0;
            }
        }
        return build(lastMillis, counter);
    }

    static UUID build(long epochMillis, int counter) {
        long mostSigBits = (epochMillis << 16) | 0x7000L | (counter & MAX_COUNTER);
        long leastSigBits = (RANDOM.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(mostSigBits, leastSigBits);
    }
}