package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.application.CashHandoverUseCase;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/** Handing cash collected by staff over to the organization: the staff side asks, the administrator side decides. */
@RestController
@RequestMapping(API_BASE)
@Tag(name = "Cash handover", description = "Staff hand collected cash over to the organization; an administrator confirms")
public class CashHandoverController {

    private final CashHandoverUseCase handovers;

    public CashHandoverController(CashHandoverUseCase handovers) {
        this.handovers = handovers;
    }

    @Operation(summary = "My cash in hand and my handover requests")
    @GetMapping("/agent/cash-handovers")
    public CommonResponseObject mine() {
        return CommonResponseObject.success(handovers.mine(user()));
    }

    @Operation(summary = "Ask to hand cash over", description = "Requires Idempotency-Key. At most what I hold, less what is already waiting.")
    @RequiresIdempotencyKey
    @PostMapping("/agent/cash-handovers")
    public CommonResponseObject request(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                        @Valid @RequestBody WalletRequests.CashHandoverRequest body) {
        return CommonResponseObject.success(handovers.request(user(), key, WireAmount.parse(body.amount()), body.note()));
    }

    @Operation(summary = "Withdraw my pending handover request")
    @PostMapping("/agent/cash-handovers/{id}/cancel")
    public CommonResponseObject cancel(@PathVariable String id) {
        return CommonResponseObject.success(handovers.cancel(user(), id));
    }

    @Operation(summary = "Handover requests of the organization", description = "PENDING unless a status is given.")
    @GetMapping("/admin/cash-handovers")
    public CommonResponseObject list(@RequestParam(required = false) String status) {
        return CommonResponseObject.success(handovers.list(user(), status));
    }

    @Operation(summary = "Confirm the cash was received", description = "Posts the OFFLINE_SETTLEMENT for the amount in the chosen app.")
    @PostMapping("/admin/cash-handovers/{id}/confirm")
    public CommonResponseObject confirm(@PathVariable String id, @Valid @RequestBody WalletRequests.CashHandoverConfirmRequest body) {
        return CommonResponseObject.success(handovers.confirm(user(), id, body.appCode(), body.note(), CurrentUser.correlationId()));
    }

    @Operation(summary = "Reject a handover request")
    @PostMapping("/admin/cash-handovers/{id}/reject")
    public CommonResponseObject reject(@PathVariable String id, @Valid @RequestBody WalletRequests.CashHandoverRejectRequest body) {
        return CommonResponseObject.success(handovers.reject(user(), id, body.reason()));
    }

    private static CallerIdentity user() {
        return CurrentUser.requireUser();
    }
}
