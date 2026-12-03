package com.railcab.franchise.adapter.in.web;

import java.time.Instant;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.SaleJournalCheckService;
import com.railcab.franchise.common.CommonResponseObject;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Compares the franchise ledger with Wallet's one SALE journal per sale (service token only, blocked at the gateway), for the
 * trial period before the ledger stops being written (docs/OPERATING_MODEL_DESIGN.md, section 6, part 4d).
 */
@RestController
@RequestMapping(WebConstants.INTERNAL_BASE + "/ledger/sale-checks")
@Tag(name = "Franchise ledger (internal)", description = "Service-to-service posting of business events to the commission ledger.")
public class InternalSaleCheckController {

    private final SaleJournalCheckService checks;

    public InternalSaleCheckController(SaleJournalCheckService checks) {
        this.checks = checks;
    }

    @Operation(summary = "Compare the ledger with Wallet over a window",
            description = "Counts the events posted in [from, to) that match Wallet, are not in Wallet (credited the old way) or differ, "
                    + "and lists up to 100 that do not match with their differences. truncated: more than 1000 ledger entries; narrow the window.")
    @GetMapping
    public ResponseEntity<CommonResponseObject> check(@RequestParam String tenantId, @RequestParam Instant from, @RequestParam Instant to) {
        return ResponseEntity.ok(CommonResponseObject.success(checks.check(tenantId.trim(), from, to)));
    }
}
