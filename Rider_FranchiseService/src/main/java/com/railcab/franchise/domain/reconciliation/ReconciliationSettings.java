package com.railcab.franchise.domain.reconciliation;

import java.time.Duration;

/**
 * How the nightly reconciliation runs (from {@code franchise.sale-reconciliation.*}).
 *
 * @param lookBackDays        UTC days before today checked every night (1 = yesterday only)
 * @param retryFailedDays     how far back a failed day is retried
 * @param maxEventsPerDay     most sales read per side and day; beyond it the run is marked truncated
 * @param maxStoredMismatches most mismatch rows stored per run
 * @param maxOrganizations    most organizations one night looks at
 * @param walletPageSize      SALE journals read from Wallet per call
 * @param lease               how long a claimed day stays reserved
 * @param recheckAfter        a day checked less than this long ago is not checked again
 */
public record ReconciliationSettings(int lookBackDays, int retryFailedDays, int maxEventsPerDay, int maxStoredMismatches, int maxOrganizations,
                                     int walletPageSize, Duration lease, Duration recheckAfter) {
}
