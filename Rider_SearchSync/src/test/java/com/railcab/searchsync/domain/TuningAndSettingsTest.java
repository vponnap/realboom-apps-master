package com.railcab.searchsync.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.railcab.searchsync.domain.error.InvalidJobException;
import com.railcab.searchsync.domain.job.Tuning;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Every knob is bounded: an out-of-range value is rejected before any read or write. */
class TuningAndSettingsTest {

    private static Tuning with(int chunk, int fetch, int bytes, int retries, int skip) {
        return new Tuning(chunk, fetch, bytes, retries, skip, Duration.ofMillis(250), Duration.ofSeconds(5), 0.0);
    }

    @Test
    void defaultsAreValidAndWithinBounds() {
        Tuning t = Tuning.defaults();
        assertThat(t.chunkSize()).isBetween(1, 5000);
        assertThat(t.maxBulkBytes()).isEqualTo(5 * 1024 * 1024);
    }

    @ParameterizedTest
    @CsvSource({"0,100,5000,3,10,chunk-size", "5001,100,5000,3,10,chunk-size", "100,0,5000,3,10,fetch-size",
            "100,5001,5000,3,10,fetch-size", "100,100,1023,3,10,max-bulk-bytes", "100,100,20971521,3,10,max-bulk-bytes",
            "100,100,5000,-1,10,retry-limit", "100,100,5000,9,10,retry-limit", "100,100,5000,3,-1,skip-limit",
            "100,100,5000,3,1001,skip-limit"})
    void outOfRangeValuesAreRejectedAndNamed(int chunk, int fetch, int bytes, int retries, int skip, String name) {
        assertThatThrownBy(() -> with(chunk, fetch, bytes, retries, skip))
                .isInstanceOf(InvalidJobException.class).hasMessageContaining(name);
    }

    @Test
    void boundaryValuesAreAccepted() {
        assertThat(with(1, 1, 1024, 0, 0)).isNotNull();
        assertThat(with(5000, 5000, 20 * 1024 * 1024, 8, 1000)).isNotNull();
    }

    @Test
    void backoffAndToleranceAreBounded() {
        assertThatThrownBy(() -> new Tuning(1, 1, 1024, 0, 0, Duration.ofMillis(10), Duration.ofSeconds(1), 0))
                .isInstanceOf(InvalidJobException.class).hasMessageContaining("backoff-initial");
        assertThatThrownBy(() -> new Tuning(1, 1, 1024, 0, 0, Duration.ofSeconds(2), Duration.ofSeconds(1), 0))
                .isInstanceOf(InvalidJobException.class).hasMessageContaining("backoff-max");
        assertThatThrownBy(() -> new Tuning(1, 1, 1024, 0, 0, Duration.ofSeconds(1), Duration.ofSeconds(2), 1.5))
                .isInstanceOf(InvalidJobException.class).hasMessageContaining("count-tolerance");
    }
}
