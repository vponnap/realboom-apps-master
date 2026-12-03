package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.PayoutUseCase;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/**
 * Payouts of the caller's own settled earnings (docs/FRANCHISE_PLAN.md step 9): an agent's AGENT_EARNINGS under {@code /me/payouts},
 * a franchise's FRANCHISE_EARNINGS under {@code /me/franchises/{franchiseId}/payouts} (the franchise must be in the caller's
 * {@code franchiseIds} token claim). The gateway allows each call by its WALLET_*_PAYOUT_* privilege.
 */
@RestController
@RequestMapping(ME_BASE)
@Tag(name = "Payouts (self)", description = "Agent and franchise payouts of settled earnings")
public class PayoutController {

    private final PayoutUseCase payouts;

    public PayoutController(PayoutUseCase payouts) {
        this.payouts = payouts;
    }

    @Operation(summary = "Ask for a payout of my settled agent earnings",
            description = "Requires Idempotency-Key (a repeat answers the same payout). At most the settled earnings less payouts "
                    + "already asked for (INSUFFICIENT_BALANCE otherwise). Sent for a second person's approval in Change Requests "
                    + "when at or above railcab.wallet.payout.approval-threshold (default: always).")
    @RequiresIdempotencyKey
    @PostMapping("/payouts")
    public CommonResponseObject requestAgent(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                             @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                             @Valid @RequestBody WalletRequests.PayoutRequest body) {
        return CommonResponseObject.success(payouts.requestAgent(CurrentUser.requireUser(), token(authorization), key, body.appCode(),
                WireAmount.parse(body.amount()), body.note()));
    }

    @Operation(summary = "My agent payouts, newest first")
    @GetMapping("/payouts")
    public CommonResponseObject agentPayouts(@RequestParam(defaultValue = DEFAULT_PAGE) Integer page,
                                             @RequestParam(defaultValue = DEFAULT_SIZE) Integer size) {
        return CommonResponseObject.success(payouts.myPayouts(CurrentUser.requireUser(), WebInputs.paging(page, size)));
    }

    @Operation(summary = "What I may withdraw from my agent earnings", description = "Settled, pending (not payable yet), reserved and available.")
    @GetMapping("/payouts/balance")
    public CommonResponseObject agentBalance() {
        return CommonResponseObject.success(payouts.myBalance(CurrentUser.requireUser()));
    }

    @Operation(summary = "Ask for a payout of a franchise's settled earnings",
            description = "The franchise must be one of the caller's (token claim franchiseIds), else 403. Otherwise as the agent payout.")
    @RequiresIdempotencyKey
    @PostMapping("/franchises/{franchiseId}/payouts")
    public CommonResponseObject requestFranchise(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                                 @RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                                 @PathVariable String franchiseId,
                                                 @Valid @RequestBody WalletRequests.PayoutRequest body) {
        return CommonResponseObject.success(payouts.requestFranchise(CurrentUser.requireUser(), token(authorization), key, franchiseId,
                body.appCode(), WireAmount.parse(body.amount()), body.note()));
    }

    @Operation(summary = "A franchise's payouts, newest first")
    @GetMapping("/franchises/{franchiseId}/payouts")
    public CommonResponseObject franchisePayouts(@PathVariable String franchiseId,
                                                 @RequestParam(defaultValue = DEFAULT_PAGE) Integer page,
                                                 @RequestParam(defaultValue = DEFAULT_SIZE) Integer size) {
        return CommonResponseObject.success(payouts.franchisePayouts(CurrentUser.requireUser(), franchiseId, WebInputs.paging(page, size)));
    }

    @Operation(summary = "What a franchise may withdraw")
    @GetMapping("/franchises/{franchiseId}/payouts/balance")
    public CommonResponseObject franchiseBalance(@PathVariable String franchiseId) {
        return CommonResponseObject.success(payouts.franchiseBalance(CurrentUser.requireUser(), franchiseId));
    }

    private static String token(String authorization) {
        return authorization != null && authorization.startsWith(BEARER_PREFIX) ? authorization.substring(BEARER_PREFIX.length()) : null;
    }
}
