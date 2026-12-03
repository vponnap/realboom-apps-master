package com.railcab.wallet.application.view;

import com.railcab.wallet.domain.model.ReconciliationMismatch;
import com.railcab.wallet.domain.model.ReconciliationRun;

import java.util.List;

/**
 * A reconciliation run (contract {@code ReconciliationRun}).
 *
 * @param runId           id
 * @param startedAt       start
 * @param finishedAt      end, or null
 * @param status          RUNNING, PASSED or FAILED
 * @param accountsChecked accounts recomputed
 * @param mismatchCount   number of mismatches
 * @param mismatches      mismatches
 */
public record ReconciliationRunView(String runId, String startedAt, String finishedAt, String status,
                                    int accountsChecked, int mismatchCount, List<ReconciliationMismatch> mismatches) {

    /** @return the view of a run */
    public static ReconciliationRunView of(ReconciliationRun r) {
        return new ReconciliationRunView(ViewFormat.id(r.id()), ViewFormat.time(r.startedAt()),
                ViewFormat.time(r.finishedAt()), r.status().name(), r.accountsChecked(), r.mismatches().size(),
                r.mismatches());
    }
}
