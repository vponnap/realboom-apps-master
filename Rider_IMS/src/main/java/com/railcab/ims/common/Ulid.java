package com.railcab.ims.common;

import java.security.SecureRandom;
import java.time.Instant;

/**
 * Minimal ULID generator (https://github.com/ulid/spec) — 48-bit millisecond timestamp followed
 * by 80 bits of randomness, Crockford base32 encoded to a 26-character string that sorts
 * lexicographically the same way it sorts chronologically. Used for {@code Movement.id}, where
 * §4.4 requires the id to be "monotonic; ordering is significant for cost-layer consumption."
 */
public final class Ulid {

    private static final char[] ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private Ulid() {
    }

    public static String next() {
        return next(Instant.now().toEpochMilli());
    }

    static String next(long epochMillis) {
        byte[] randomness = new byte[10];
        RANDOM.nextBytes(randomness);

        char[] chars = new char[26];
        long time = epochMillis;
        for (int i = 9; i >= 0; i--) {
            chars[i] = ALPHABET[(int) (time & 0x1F)];
            time >>>= 5;
        }

        // 80 bits of randomness packed into 16 base32 characters (5 bits each).
        long randHi = ((long) (randomness[0] & 0xFF) << 32)
                | ((long) (randomness[1] & 0xFF) << 24)
                | ((long) (randomness[2] & 0xFF) << 16)
                | ((long) (randomness[3] & 0xFF) << 8)
                | (randomness[4] & 0xFF);
        long randLo = ((long) (randomness[5] & 0xFF) << 32)
                | ((long) (randomness[6] & 0xFF) << 24)
                | ((long) (randomness[7] & 0xFF) << 16)
                | ((long) (randomness[8] & 0xFF) << 8)
                | (randomness[9] & 0xFF);

        // Big-endian fill, least-significant chunk goes rightmost — same pattern as the timestamp
        // above. randLo holds the low 40 bits (from the last 5 source bytes) so it fills the
        // trailing 8 characters; randHi holds the high 40 bits and fills the 8 before that.
        for (int i = 25; i >= 18; i--) {
            chars[i] = ALPHABET[(int) (randLo & 0x1F)];
            randLo >>>= 5;
        }
        for (int i = 17; i >= 10; i--) {
            chars[i] = ALPHABET[(int) (randHi & 0x1F)];
            randHi >>>= 5;
        }
        return new String(chars);
    }
}
