package io.github.brodymccoleman.chat.message;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class UuidV7Test {

    @Test
    void generatesVersion7WithStandardVariant() {
        UUID id = UuidV7.generate();

        assertThat(id.version()).isEqualTo(7);
        assertThat(id.variant()).isEqualTo(2);
    }

    @Test
    void embedsTimestampInFirst48Bits() {
        long millis = 1_700_000_000_000L;

        UUID id = UuidV7.build(millis, 0);

        assertThat(id.getMostSignificantBits() >>> 16).isEqualTo(millis);
    }

    @Test
    void laterTimestampsSortAfterEarlierOnes() {
        UUID earlier = UuidV7.build(1_700_000_000_000L, 0xFFF);
        UUID later = UuidV7.build(1_700_000_000_001L, 0);

        assertThat(earlier).isLessThan(later);
    }

    @Test
    void idsGeneratedInARowAreStrictlyIncreasing() {
        UUID previous = UuidV7.generate();
        for (int i = 0; i < 10_000; i++) {
            UUID next = UuidV7.generate();
            assertThat(next).isGreaterThan(previous);
            previous = next;
        }
    }
}