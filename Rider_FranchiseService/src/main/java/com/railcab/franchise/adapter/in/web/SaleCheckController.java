package com.railcab.franchise.adapter.in.web;

import java.time.Instant;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.SaleJournalCheckService;
import com.railcab.franchise.common.CommonResponseObject;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Staff view of the ledger-versus-Wallet comparison for the caller's organization (privilege FRANCHISE_SALE_CHECK_LIST at the
 * gateway), watched every day during the trial before the franchise ledger is retired (docs/FRANCHISE_ROLLOUT_TRACKER.md, R-07).
 */
@RestController
@RequestMapping(WebConstants.BASE + "/ledger/sale-checks")
@Tag(name = "Franchise ledger", description = "Commission ledger entries, statements and the comparison with Wallet.")
public class SaleCheckController {

    private final SaleJournalCheckService checks;

    public SaleCheckController(SaleJournalCheckService checks) {
        this.checks = checks;
    }

    @Operation(summary = "Compare the ledger with Wallet over a window",
            description = "How many events posted in [from, to) match Wallet, are not in Wallet (still credited the old way) or differ, "
                    + "with up to 100 that do not match and their differences. truncated: more than 1000 ledger entries; narrow the window.")
    @GetMapping
    public CommonResponseObject check(@RequestParam Instant from, @RequestParam Instant to) {
        return CommonResponseObject.success(checks.check(CallerContext.tenant(), from, to));
    }
}
