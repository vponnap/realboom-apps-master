package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.application.PayoutUseCase;
import com.railcab.wallet.common.CommonResponseObject;
import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/** Called by the approval process (Workflow) after a payout change request is approved; never routed through the public gateway. */
@RestController
@RequestMapping(INTERNAL_BASE + "/payouts/approvals")
@Tag(name = "Payout approvals (internal)", description = "Posts an approved agent or franchise payout")
public class InternalPayoutController {

    private final PayoutUseCase payouts;
    private final Clock clock;

    public InternalPayoutController(PayoutUseCase payouts, Clock clock) {
        this.payouts = payouts;
        this.clock = clock;
    }

    @Operation(summary = "Post an approved payout (EARNINGS_PAYOUT)",
            description = "200 posted (or already posted). 409 the request is not one this wallet signed, does not match the payout, "
                    + "was approved by its requester, or the posting is refused (not retried). 503 a dependency is down (retried).")
    @PostMapping(value = "/apply", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<CommonResponseObject> apply(@RequestBody String body) {
        try {
            return ResponseEntity.ok(CommonResponseObject.success(payouts.applyApproval(body)));
        } catch (WalletDomainException e) {
            HttpStatus status = e.errorCode() == WalletErrorCode.DOWNSTREAM_UNAVAILABLE || e.errorCode() == WalletErrorCode.BUSY
                    ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.CONFLICT;
            return ResponseEntity.status(status).body(CommonResponseObject.failure(e.getMessage(), e.errorCode().name(), clock.instant()));
        }
    }
}
