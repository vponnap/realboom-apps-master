package com.railcab.ims.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class UlidTest {

    @Test
    void isTwentySixCrockfordBase32Characters() {
        String id = Ulid.next();
        assertThat(id).hasSize(26);
        assertThat(id).matches("[0-9A-HJKMNP-TV-Z]{26}");
    }

    @Test
    void laterTimestampSortsAfterEarlierTimestamp() {
        String earlier = Ulid.next(1_000_000_000_000L);
        String later = Ulid.next(1_000_000_000_001L);
        assertThat(earlier.substring(0, 10)).isLessThan(later.substring(0, 10));
    }

    @Test
    void generatesUniqueValues() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            assertThat(seen.add(Ulid.next())).isTrue();
        }
    }
}
