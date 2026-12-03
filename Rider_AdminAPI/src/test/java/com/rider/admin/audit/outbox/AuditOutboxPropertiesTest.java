package com.rider.admin.audit.outbox;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class AuditOutboxPropertiesTest {

    @Test
    void defaultsAreSafeAndBounded() {
        AuditOutboxProperties p = AuditOutboxProperties.defaults();

        assertThat(p.maxRows()).isEqualTo(100_000);
        assertThat(p.retention()).isEqualTo(Duration.ofDays(30));
        assertThat(p.batchSize()).isEqualTo(100);
        assertThat(p.maxBatchesPerRun()).isEqualTo(20);
        assertThat(p.backoffBase()).isEqualTo(Duration.ofSeconds(5));
        assertThat(p.backoffMax()).isEqualTo(Duration.ofMinutes(15));
        assertThat(p.leaseDuration()).isEqualTo(Duration.ofSeconds(60));
    }

    @Test
    void invalidValuesFallBackAndBatchSizeIsCappedAtTheIngestLimit() {
        AuditOutboxProperties p = new AuditOutboxProperties(-1, Duration.ZERO, 9_000, 0,
                Duration.ofSeconds(-3), Duration.ZERO, Duration.ofSeconds(-1));

        assertThat(p.maxRows()).isEqualTo(100_000);
        assertThat(p.retention()).isEqualTo(Duration.ofDays(30));
        assertThat(p.batchSize()).isEqualTo(500);
        assertThat(p.maxBatchesPerRun()).isEqualTo(20);
        assertThat(p.backoffBase()).isEqualTo(Duration.ofSeconds(5));
        assertThat(new AuditOutboxProperties(5, Duration.ofHours(1), 10, 2, Duration.ofSeconds(1),
                Duration.ofSeconds(9), Duration.ofSeconds(7)).leaseDuration()).isEqualTo(Duration.ofSeconds(7));
    }
}
