package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.ApprovalUseCase;
import com.railcab.wallet.application.WalletCommands;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/**
 * Sends a large grant, float top-up or adjustment for a second person's approval. The review is done by the approval process
 * (Change Requests); this only creates the request, as the signed-in administrator.
 */
@RestController
@RequestMapping(ADMIN_BASE + "/approvals")
@Tag(name = "Approvals", description = "Second-person approval of large manual money movements, through Change Requests")
public class ApprovalRequestController {

    private final ApprovalUseCase approvals;

    public ApprovalRequestController(ApprovalUseCase approvals) {
        this.approvals = approvals;
    }

    @Operation(summary = "Send a grant for approval")
    @PostMapping("/grants")
    public CommonResponseObject grant(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
                                      @Valid @RequestBody WalletRequests.GrantRequest body) {
        return CommonResponseObject.success(approvals.requestGrant(CurrentUser.requireUser(), token(authorization),
                new WalletCommands.Grant(body.userId(), WireAmount.parse(body.amount()), body.appCode(), body.reason())));
    }

    @Operation(summary = "Send a float top-up for approval")
    @PostMapping("/float-topups/{agentUserId}")
    public CommonResponseObject floatTopUp(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization, @PathVariable String agentUserId,
                                           @Valid @RequestBody WalletRequests.FloatTopUpRequest body) {
        return CommonResponseObject.success(approvals.requestFloatTopUp(CurrentUser.requireUser(), token(authorization),
                new WalletCommands.FloatTopUp(agentUserId, WireAmount.parse(body.amount()), body.appCode(), body.reason())));
    }

    @Operation(summary = "Send an adjustment for approval")
    @PostMapping("/adjustments")
    public CommonResponseObject adjustment(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
                                           @Valid @RequestBody WalletRequests.AdjustmentRequest body) {
        return CommonResponseObject.success(approvals.requestAdjustment(CurrentUser.requireUser(), token(authorization),
                new WalletCommands.Adjustment(body.accountId(), body.direction(), WireAmount.parse(body.amount()), body.appCode(), body.reason())));
    }

    private static String token(String authorization) {
        return authorization != null && authorization.startsWith(BEARER_PREFIX) ? authorization.substring(BEARER_PREFIX.length()) : null;
    }
}
