package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.PartnerFloatUseCase;
import com.railcab.wallet.application.WalletCommands;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/**
 * Admin view of partner floats. Top-up, credit limit and adjustment reuse the agent float endpoints
 * ({@code /admin/agents/{id}/float-topups}, {@code /credit-limit}, {@code /admin/adjustments}). Each call is allowed by the
 * gateway through its own WALLET_ADMIN_PARTNER_FLOAT_* privilege; the organization comes from the token.
 */
@RestController
@Tag(name = "Admin partner float", description = "Partner float summary, alert threshold, below-alert list and settlements")
public class AdminPartnerFloatController {

    private final PartnerFloatUseCase floats;

    public AdminPartnerFloatController(PartnerFloatUseCase floats) {
        this.floats = floats;
    }

    @Operation(summary = "A partner float")
    @GetMapping(ADMIN_PARTNER_FLOATS + "/{userId}")
    public CommonResponseObject read(@PathVariable String userId) {
        return CommonResponseObject.success(floats.summary(CurrentUser.requireUser().tenantId(), userId));
    }

    @Operation(summary = "Floats below their alert threshold (lowest balance first), for follow-up")
    @GetMapping(ADMIN_PARTNER_FLOAT_ALERTS)
    public CommonResponseObject belowAlert(@RequestParam(defaultValue = DEFAULT_PAGE) Integer page,
                                           @RequestParam(defaultValue = DEFAULT_SIZE) Integer size) {
        return CommonResponseObject.success(floats.belowAlert(CurrentUser.requireUser().tenantId(),
                WebInputs.paging(page, size)));
    }

    @Operation(summary = "Set or clear the minimum-balance alert threshold of a float")
    @PutMapping(ADMIN_PARTNER_FLOATS + "/{userId}/alert-threshold")
    public CommonResponseObject alertThreshold(@PathVariable String userId,
                                               @Valid @RequestBody WalletRequests.AlertThresholdRequest body) {
        return CommonResponseObject.success(floats.setAlertThreshold(CurrentUser.requireUser(),
                CurrentUser.correlationId(), new WalletCommands.AlertThreshold(userId, WireAmount.parse(body.threshold()), body.reason())));
    }

    @Operation(summary = "Settle a partner float (PARTNER_FLOAT_SETTLEMENT)",
            description = "DEBIT draws the float down (409 FLOAT_LIMIT_EXCEEDED beyond balance + credit limit), CREDIT builds it up.")
    @RequiresIdempotencyKey
    @PostMapping(ADMIN_PARTNER_FLOATS + "/{userId}/settlements")
    public CommonResponseObject settle(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                       @PathVariable String userId,
                                       @Valid @RequestBody WalletRequests.AdminPartnerSettlementRequest body) {
        return CommonResponseObject.success(floats.adminSettlement(CurrentUser.requireUser(), key,
                CurrentUser.correlationId(), new WalletCommands.PartnerFloatSettlement(userId, body.appCode(),
                        WireAmount.parse(body.amount()), body.direction(), null, null, body.reason())));
    }
}
