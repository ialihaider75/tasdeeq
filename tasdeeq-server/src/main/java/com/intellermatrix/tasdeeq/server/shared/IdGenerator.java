package com.intellermatrix.tasdeeq.server.shared;

import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Clock;

/**
 * Hand-rolled ULID generation (Crockford base32: 48-bit timestamp, 80-bit randomness) so every
 * id is prefixed, time-sortable, and collision-resistant without adding a dependency for it.
 */
@Component
public class IdGenerator {

    private static final char[] CROCKFORD_BASE32 = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final Clock clock;

    public IdGenerator(Clock clock) {
        this.clock = clock;
    }

    public String newId(IdPrefix prefix) {
        return String.format("%s%s%s", prefix.value(), encodeTimestamp(clock.millis()), encodeRandomness(randomBytes()));
    }

    private byte[] randomBytes() {
        byte[] bytes = new byte[10];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    private String encodeTimestamp(long timestamp) {
        char[] chars = new char[10];
        for (int i = 9; i >= 0; i--) {
            chars[i] = CROCKFORD_BASE32[(int) (timestamp & 0x1F)];
            timestamp >>>= 5;
        }
        return new String(chars);
    }

    private String encodeRandomness(byte[] randomness) {
        StringBuilder encoded = new StringBuilder(16);
        int bitBuffer = 0;
        int bitsInBuffer = 0;
        for (byte b : randomness) {
            bitBuffer = (bitBuffer << 8) | (b & 0xFF);
            bitsInBuffer += 8;
            while (bitsInBuffer >= 5) {
                bitsInBuffer -= 5;
                encoded.append(CROCKFORD_BASE32[(bitBuffer >> bitsInBuffer) & 0x1F]);
            }
        }
        return encoded.toString();
    }
}
