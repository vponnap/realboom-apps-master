package com.railcab.franchise.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;

import com.railcab.franchise.domain.commission.SaleOutboxStatus;
import com.railcab.franchise.domain.commission.SalePostingOutbox.QueuedSale;
import com.railcab.franchise.domain.commission.WalletPosting;
import com.railcab.franchise.support.PostgresTestDatabase;

/** The sale posting outbox (V28) on a real PostgreSQL: one row per sale per organization, leases, retries and closing. */
class SalePostingOutboxOnPostgresTest {

    private static final Instant NOW = PostgresTestDatabase.NOW;

    private PostgresTestDatabase db;
    private JdbcSalePostingOutbox outbox;

    @BeforeEach
    void setUp() {
        db = PostgresTestDatabase.fresh();
        outbox = new JdbcSalePostingOutbox(db.jdbc());
    }

    private static QueuedSale sale(String id, String tenant, String event) {
        return new QueuedSale(id, tenant, event, "BESTRIDE", "RIDE_COMPLETED", WalletPosting.SaleSource.GATEWAY, null, 0);
    }

    private String status(String tenant, String event) {
        return db.jdbc().queryForObject("select status from sale_posting_outbox where tenant_id = :t and event_id = :e",
                new MapSqlParameterSource("t", tenant).addValue("e", event), String.class);
    }

    @Test
    void aSaleIsQueuedOncePerOrganization() {
        outbox.enqueue(sale("q1", "org-a", "evt-1"), NOW);
        outbox.enqueue(sale("q2", "org-a", "evt-1"), NOW);
        outbox.enqueue(sale("q3", "org-b", "evt-1"), NOW);

        assertThat(outbox.pendingCount()).isEqualTo(2);
    }

    @Test
    void aDirectCollectionKeepsItsChannelWhileQueued() {
        outbox.enqueue(new QueuedSale("q1", "org-a", "evt-1", "BESTRIDE", "RIDE_COMPLETED", WalletPosting.SaleSource.CASH, null, 0, "UPI"), NOW);
        outbox.enqueue(sale("q2", "org-a", "evt-2"), NOW);

        assertThat(outbox.claimDue(10, NOW, Duration.ofSeconds(60))).extracting(QueuedSale::eventId, QueuedSale::channel)
                .containsExactlyInAnyOrder(org.assertj.core.groups.Tuple.tuple("evt-1", "UPI"), org.assertj.core.groups.Tuple.tuple("evt-2", null));
    }

    @Test
    void aClaimedSaleIsLeasedUntilItsLeaseRunsOut() {
        outbox.enqueue(sale("q1", "org-a", "evt-1"), NOW);

        List<QueuedSale> first = outbox.claimDue(10, NOW, Duration.ofSeconds(60));
        assertThat(first).extracting(QueuedSale::eventId, QueuedSale::source).containsExactly(
                org.assertj.core.groups.Tuple.tuple("evt-1", WalletPosting.SaleSource.GATEWAY));
        assertThat(outbox.claimDue(10, NOW.plusSeconds(30), Duration.ofSeconds(60))).isEmpty();
        assertThat(outbox.claimDue(10, NOW.plusSeconds(61), Duration.ofSeconds(60))).hasSize(1);
    }

    @Test
    void aRetryWaitsUntilItsNextAttempt() {
        outbox.enqueue(sale("q1", "org-a", "evt-1"), NOW);
        outbox.claimDue(10, NOW, Duration.ofSeconds(60));

        outbox.retryLater("org-a", "q1", 1, NOW.plusSeconds(300), "x".repeat(800));

        assertThat(outbox.claimDue(10, NOW.plusSeconds(100), Duration.ofSeconds(60))).isEmpty();
        assertThat(outbox.claimDue(10, NOW.plusSeconds(301), Duration.ofSeconds(60))).extracting(QueuedSale::attempts).containsExactly(1);
    }

    @Test
    void closingTouchesOnlyTheNamedOrganizationsPendingRow() {
        outbox.enqueue(sale("q1", "org-a", "evt-1"), NOW);
        outbox.enqueue(sale("q2", "org-b", "evt-1"), NOW);

        outbox.close("org-a", "evt-1", SaleOutboxStatus.DELIVERED, NOW, null);
        outbox.close("org-a", "evt-1", SaleOutboxStatus.REFUSED, NOW, "late");

        assertThat(status("org-a", "evt-1")).isEqualTo("DELIVERED");
        assertThat(status("org-b", "evt-1")).isEqualTo("PENDING");
        assertThat(outbox.claimDue(10, NOW, Duration.ofSeconds(60))).extracting(QueuedSale::tenantId).containsExactly("org-b");
    }
}
