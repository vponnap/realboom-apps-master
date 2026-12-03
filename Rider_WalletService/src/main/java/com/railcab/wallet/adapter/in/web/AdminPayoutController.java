package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.PayoutUseCase;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/**
 * Staff view and follow-up of agent and franchise payouts in the caller's organization. Approval itself is a second person's
 * decision in Change Requests (the approval process calls the wallet back); here staff record what the bank did.
 */
@RestController
@RequestMapping(ADMIN_BASE + "/payouts")
@Tag(name = "Payouts (staff)", description = "Agent and franchise payouts: list, paid, returned, rejected")
public class AdminPayoutController {

    private final PayoutUseCase payouts;

    public AdminPayoutController(PayoutUseCase payouts) {
        this.payouts = payouts;
    }

    @Operation(summary = "Payouts of the organization, newest first", description = "Filters: ownerType (AGENT, FRANCHISE), ownerId, status.")
    @GetMapping
    public CommonResponseObject list(@RequestParam(required = false) String ownerType, @RequestParam(required = false) String ownerId,
                                     @RequestParam(required = false) String status,
                                     @RequestParam(defaultValue = DEFAULT_PAGE) Integer page,
                                     @RequestParam(defaultValue = DEFAULT_SIZE) Integer size) {
        return CommonResponseObject.success(payouts.adminList(CurrentUser.requireUser(), ownerType, ownerId, status,
                WebInputs.paging(page, size)));
    }

    @Operation(summary = "One payout")
    @GetMapping("/{payoutId}")
    public CommonResponseObject get(@PathVariable String payoutId) {
        return CommonResponseObject.success(payouts.adminGet(CurrentUser.requireUser(), payoutId));
    }

    @Operation(summary = "Record that the bank paid an approved payout", description = "409 PAYOUT_STATE unless it is APPROVED.")
    @PutMapping("/{payoutId}/paid")
    public CommonResponseObject paid(@PathVariable String payoutId, @Valid @RequestBody WalletRequests.PayoutPaidRequest body) {
        return CommonResponseObject.success(payouts.markPaid(CurrentUser.requireUser(), payoutId, body.bankReference()));
    }

    @Operation(summary = "Record that the bank returned a payout",
            description = "Requires Idempotency-Key. An EARNINGS_PAYOUT_RETURN journal puts the money back in the earnings, once. "
                    + "409 PAYOUT_STATE unless it is APPROVED or PAID.")
    @RequiresIdempotencyKey
    @PutMapping("/{payoutId}/returned")
    public CommonResponseObject returned(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                         @PathVariable String payoutId, @Valid @RequestBody WalletRequests.PayoutReasonRequest body) {
        return CommonResponseObject.success(payouts.markReturned(CurrentUser.requireUser(), key, payoutId, body.reason()));
    }

    @Operation(summary = "Reject a payout still waiting for approval", description = "Frees its reservation. 409 PAYOUT_STATE otherwise.")
    @PutMapping("/{payoutId}/rejection")
    public CommonResponseObject reject(@PathVariable String payoutId, @Valid @RequestBody WalletRequests.PayoutReasonRequest body) {
        return CommonResponseObject.success(payouts.reject(CurrentUser.requireUser(), payoutId, body.reason()));
    }
}
