package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.TreasuryService;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/** The organization's issuing budget per app. */
@RestController
@RequestMapping(ADMIN_BASE + "/treasury")
@Tag(name = "Treasury", description = "How many credits the organization may still issue, per app")
public class TreasuryController {

    private final TreasuryService treasury;

    public TreasuryController(TreasuryService treasury) {
        this.treasury = treasury;
    }

    @Operation(summary = "Budgets and recent movements", description = "An app without a budget is not limited.")
    @GetMapping
    public CommonResponseObject view() {
        return CommonResponseObject.success(treasury.view(CurrentUser.requireUser()));
    }

    @Operation(summary = "Add to or remove from a budget", description = "Requires Idempotency-Key. The first allocation of an app switches limiting on for it.")
    @RequiresIdempotencyKey
    @PostMapping("/allocations")
    public CommonResponseObject allocate(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                         @Valid @RequestBody WalletRequests.TreasuryAllocationRequest body) {
        return CommonResponseObject.success(treasury.allocate(CurrentUser.requireUser(), key, body.appCode(), WireAmount.parse(body.amount()), body.direction(), body.note()));
    }
}
