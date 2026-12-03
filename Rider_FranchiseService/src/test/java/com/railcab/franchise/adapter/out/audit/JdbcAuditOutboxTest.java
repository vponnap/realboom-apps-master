package com.railcab.franchise.adapter.out.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;

import com.railcab.franchise.support.PostgresTestDatabase;

/** The audit outbox on a real PostgreSQL: idempotent insert, leased claims, retries, bounded deletes. */
class JdbcAuditOutboxTest {
    private static final Instant NOW = Instant.parse("2026-10-31T10:00:00Z");

    private JdbcAuditOutbox outbox;
    private PostgresTestDatabase db;

    @BeforeEach
    void setUp() {
        PostgresTestDatabase db = PostgresTestDatabase.fresh();
        this.db = db;
        outbox = new JdbcAuditOutbox(db.jdbc(), new DataSourceTransactionManager(db.dataSource()));
    }

    @Test
    void anEventIsStoredOnceAndAnOverlongIdIsCutToTheColumn() {
        outbox.add("e1", "org-a", "{\"a\":1}", NOW);
        outbox.add("e1", "org-a", "{\"a\":2}", NOW);
        outbox.add("x".repeat(80), "t".repeat(80), "{}", NOW);

        assertThat(outbox.count()).isEqualTo(2);
        List<AuditOutbox.Entry> claimed = outbox.claim(10, NOW, Duration.ofSeconds(30));
        assertThat(claimed).hasSize(2);
        assertThat(claimed.get(0).payload()).isEqualTo("{\"a\":1}");
        assertThat(claimed.get(1).eventId()).hasSize(64);
        assertThat(claimed.get(1).tenantId()).hasSize(64);
    }

    @Test
    void aClaimedRowIsLeasedSoASecondDrainerDoesNotGetItUntilTheLeaseEnds() {
        outbox.add("e1", "org-a", "{}", NOW);

        assertThat(outbox.claim(10, NOW, Duration.ofSeconds(30))).hasSize(1);
        assertThat(outbox.claim(10, NOW.plusSeconds(5), Duration.ofSeconds(30))).isEmpty();
        assertThat(outbox.claim(10, NOW.plusSeconds(31), Duration.ofSeconds(30))).hasSize(1);
        assertThat(outbox.claim(10, NOW, Duration.ofSeconds(30))).isEmpty();
    }

    @Test
    void aFailedRowIsRescheduledWithItsAttemptsAndDeliveredRowsAreRemoved() {
        outbox.add("e1", "org-a", "{}", NOW);
        outbox.add("e2", "org-a", "{}", NOW);
        outbox.claim(10, NOW, Duration.ofSeconds(30));

        outbox.reschedule("e1", 3, NOW.plusSeconds(100));

        assertThat(outbox.claim(10, NOW.plusSeconds(20), Duration.ofSeconds(30))).isEmpty();
        List<AuditOutbox.Entry> later = outbox.claim(10, NOW.plusSeconds(101), Duration.ofSeconds(30));
        assertThat(later).extracting(AuditOutbox.Entry::eventId).containsExactly("e1", "e2");
        assertThat(later.get(0).attempts()).isEqualTo(3);

        outbox.delete(List.of());
        outbox.delete(List.of("e1"));
        assertThat(outbox.count()).isEqualTo(1);
    }

    @Test
    void theOldestRowsPastACutoffCanBeDroppedUpToALimitButNewerOnesNever() {
        outbox.add("old-1", "org-a", "{}", NOW.minus(Duration.ofHours(10)));
        outbox.add("old-2", "org-a", "{}", NOW.minus(Duration.ofHours(9)));
        outbox.add("new-1", "org-a", "{}", NOW);

        assertThat(outbox.deleteOldest(NOW.minus(Duration.ofHours(1)), 1)).isEqualTo(1);
        assertThat(outbox.deleteOldest(NOW.minus(Duration.ofHours(1)), 10)).isEqualTo(1);
        assertThat(outbox.deleteOldest(NOW.minus(Duration.ofHours(1)), 10)).isZero();
        assertThat(outbox.count()).isEqualTo(1);
    }
}
