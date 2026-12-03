package com.railcab.franchise.application;

import java.util.List;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.reconciliation.ReconciliationRun;
import com.railcab.franchise.domain.reconciliation.SaleReconciler;

/** What staff read of the nightly Franchise-Wallet sale reconciliation, for the session's organization. */
public interface SaleReconciliationUseCase {

    /** One run with its per-vertical totals and one page of its mismatches. */
    record RunDetail(ReconciliationRun run, List<SaleReconciler.VerticalTotal> verticals, Paging.Result<SaleReconciler.Mismatch> mismatches) {
    }

    /** The organization's runs, newest day first. */
    Paging.Result<ReconciliationRun> runs(String tenantId, Paging.Query page);

    /** One run of the organization; not found for another organization's run. */
    RunDetail run(String tenantId, String runId, Paging.Query mismatchPage);
}
