package com.interviewcoach.common.id;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.UUID;

/**
 * Generates RFC 9562 UUIDv7 identifiers: 48-bit Unix epoch milliseconds,
 * version 7, variant 2, and monotonic sequence within the same millisecond.
 */
public final class UuidV7 {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Object LOCK = new Object();

    private static long lastMillis = -1L;
    private static int lastSeq = 0;

    private UuidV7() {
    }

    public static UUID generate() {
        long millis;
        int seq;
        synchronized (LOCK) {
            long now = Instant.now().toEpochMilli();
            if (now > lastMillis) {
                lastMillis = now;
                // Initialize sequence in lower half of 12-bit space to leave room for bursts.
                lastSeq = RANDOM.nextInt(2048);
            } else if (lastSeq < 4095) {
                lastSeq++;
            } else {
                // Sequence exhausted within this millisecond; advance clock logically.
                lastMillis++;
                lastSeq = RANDOM.nextInt(2048);
            }
            millis = lastMillis;
            seq = lastSeq;
        }

        long msb = (millis & 0xFFFF_FFFF_FFFFL) << 16;
        msb |= 0x7000L;               // version 7
        msb |= (seq & 0x0FFFL);       // 12-bit monotonic rand_a

        long lsb = RANDOM.nextLong();
        lsb = (lsb & 0x3FFF_FFFF_FFFF_FFFFL) | 0x8000_0000_0000_0000L; // RFC 4122/9562 variant 10xx

        return new UUID(msb, lsb);
    }

    public static long extractEpochMillis(UUID uuid) {
        return uuid.getMostSignificantBits() >>> 16;
    }
}
