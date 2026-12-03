package com.railcab.franchise.adapter.in.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.SaleReconciliationUseCase;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.Paging;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Staff view of the nightly Franchise-Wallet sale reconciliation for the session's organization: the runs (privilege
 * FRANCHISE_SALE_RECONCILIATION_LIST) and one run's per-vertical totals and mismatches (FRANCHISE_SALE_RECONCILIATION_READ).
 */
@RestController
@RequestMapping(WebConstants.BASE + "/ledger/sale-checks/nightly")
@Tag(name = "Franchise ledger", description = "Commission ledger entries, statements and the comparison with Wallet.")
public class SaleReconciliationController {

    private final SaleReconciliationUseCase reconciliation;

    public SaleReconciliationController(SaleReconciliationUseCase reconciliation) {
        this.reconciliation = reconciliation;
    }

    @Operation(summary = "List the nightly reconciliation runs",
            description = "One run per UTC day, newest first: MATCHED, MISMATCHED, FAILED (retried the next night) or RUNNING, with the "
                    + "number of sales on each side, how many agree and how many do not.")
    @GetMapping
    public CommonResponseObject runs(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(reconciliation.runs(CallerContext.tenant(), new Paging.Query(page, size)));
    }

    @Operation(summary = "Read one nightly reconciliation run",
            description = "Counts and gross per vertical on each side, and one page of the sales that do not agree (missing in Wallet, "
                    + "missing in Franchise, amount differs, split differs).")
    @GetMapping("/{runId}")
    public CommonResponseObject run(@PathVariable String runId, @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "50") int size) {
        return CommonResponseObject.success(reconciliation.run(CallerContext.tenant(), runId, new Paging.Query(page, size)));
    }
}
