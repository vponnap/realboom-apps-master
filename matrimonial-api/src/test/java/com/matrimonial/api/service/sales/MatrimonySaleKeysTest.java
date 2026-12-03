package com.matrimonial.api.service.sales;

import com.matrimonial.api.service.wallet.OfflineCashLedgerService;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** Event ids are deterministic and never collide with the old offline-collection key; the backoff doubles up to its cap. */
class MatrimonySaleKeysTest {

    @Test
    void aGatewaySaleIsKeyedByItsPayment() {
        assertThat(MatrimonySaleKeys.gatewaySaleEventId("txn-1")).isEqualTo("MATRIMONY:SALE:txn-1");
    }

    @Test
    void anOfflineSaleIsKeyedByItsProfileAndIsNotTheOldCollectionKey() {
        assertThat(MatrimonySaleKeys.offlineSaleEventId("p1")).isEqualTo("MATRIMONY:OFFLINE_SALE:p1")
                .isNotEqualTo(OfflineCashLedgerService.idempotencyKey("p1"));
    }

    @Test
    void theBackoffDoublesPerFailureAndStopsAtTheMaximum() {
        Duration base = Duration.ofMinutes(5);
        Duration max = Duration.ofHours(6);

        assertThat(MatrimonySaleKeys.backoff(0, base, max)).isEqualTo(Duration.ofMinutes(5));
        assertThat(MatrimonySaleKeys.backoff(1, base, max)).isEqualTo(Duration.ofMinutes(10));
        assertThat(MatrimonySaleKeys.backoff(3, base, max)).isEqualTo(Duration.ofMinutes(40));
        assertThat(MatrimonySaleKeys.backoff(10, base, max)).isEqualTo(max);
        assertThat(MatrimonySaleKeys.backoff(1_000, base, max)).isEqualTo(max);
        assertThat(MatrimonySaleKeys.backoff(-1, base, max)).isEqualTo(base);
    }

    @Test
    void longErrorsAreCutToWhatASaleKeeps() {
        assertThat(MatrimonySaleKeys.truncate(null)).isNull();
        assertThat(MatrimonySaleKeys.truncate("short")).isEqualTo("short");
        assertThat(MatrimonySaleKeys.truncate("x".repeat(800))).hasSize(MatrimonySalesConstants.MAX_ERROR_LENGTH);
    }
}
