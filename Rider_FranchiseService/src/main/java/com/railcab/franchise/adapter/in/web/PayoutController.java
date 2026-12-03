package com.railcab.franchise.adapter.in.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.adapter.in.web.CoreRequests.PayoutDecisionRequest;
import com.railcab.franchise.adapter.in.web.CoreRequests.PayoutRequestBody;
import com.railcab.franchise.application.EarningsQueryUseCase;
import com.railcab.franchise.application.PayoutUseCase;
import com.railcab.franchise.common.CommonRequestMapper;
import com.railcab.franchise.common.CommonRequestObject;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.EnumParser;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.payout.PayoutRequestStore;
import com.railcab.franchise.domain.payout.PayoutStatus;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Payouts. A person asks for themself (the token subject): Franchise checks the franchise and the payout rule, the wallet (the only
 * ledger of money) checks the balance and runs the approval. Staff can still list and decide the older Franchise payout requests
 * (shadow mode); the decider is the token subject and cannot be the person the payout is for.
 */
@RestController
@RequestMapping(WebConstants.BASE + "/payouts")
@Tag(name = "Franchise payouts", description = "Payout requests, forwarded to the wallet.")
public class PayoutController {

    private final PayoutUseCase payouts;
    private final EarningsQueryUseCase earnings;
    private final CommonRequestMapper requestMapper;

    public PayoutController(PayoutUseCase payouts, EarningsQueryUseCase earnings, CommonRequestMapper requestMapper) {
        this.payouts = payouts;
        this.earnings = earnings;
        this.requestMapper = requestMapper;
    }

    @Operation(summary = "Request a payout", description = "For the signed-in person: party OWNER pays out the franchise's earnings, AGENT their own agent earnings. At least the payout rule's minimum; the wallet refuses more than the settled earnings less payouts waiting (409) and sends it for approval. Send an Idempotency-Key so a repeat answers the same payout. 503 when the wallet cannot be reached. Payload is a PayoutRequestBody.")
    @PostMapping
    public ResponseEntity<CommonResponseObject> request(@RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false) String authorization,
                                                        @RequestHeader(name = WebConstants.IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
                                                        @Valid @RequestBody CommonRequestObject body) {
        PayoutRequestBody r = requestMapper.requireRequestObject(body, PayoutRequestBody.class);
        return ResponseEntity.status(HttpStatus.CREATED).body(CommonResponseObject.success(EarningsResponses.payout(payouts.request(CallerContext.tenant(),
                CallerContext.userId(), authorization, idempotencyKey, new PayoutUseCase.RequestCommand(r.franchiseId(),
                        EnumParser.parse(CommissionParty.class, r.party(), "party"), r.amount().value(), r.amount().code(), r.appCode(), r.note())))));
    }

    @Operation(summary = "List payout requests", description = "The older Franchise payout requests of the organization, newest first; filter by status, franchise or person. New payouts are listed by the wallet (admin payouts).")
    @GetMapping
    public CommonResponseObject list(@RequestParam(required = false) String status, @RequestParam(required = false) String franchiseId,
                                     @RequestParam(required = false) String partyUserId, @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(payouts.list(CallerContext.tenant(),
                new PayoutRequestStore.Filter(EnumParser.parseOrNull(PayoutStatus.class, status, "status"), franchiseId, partyUserId), new Paging.Query(page, size))
                .map(MoneyResponses::payout));
    }

    @Operation(summary = "List my payouts", description = "From the wallet, newest first: account=AGENT (default, the caller's own) or FRANCHISE (with franchiseId, one the caller owns). 503 when the wallet cannot be reached.")
    @GetMapping("/mine")
    public CommonResponseObject mine(@RequestParam(required = false) String account, @RequestParam(required = false) String franchiseId,
                                     @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(earnings.myPayouts(CallerContext.tenant(), CallerContext.userId(), LedgerController.account(account, franchiseId),
                new Paging.Query(page, size)).map(EarningsResponses::payout));
    }

    @Operation(summary = "Approve or reject a payout request", description = "An older Franchise request: REQUESTED to APPROVED or REJECTED. Repeating the same decision is harmless; the opposite decision is 409; deciding your own request is 403. Approval pays nothing. Payload is a PayoutDecisionRequest.")
    @PutMapping("/{id}/decision")
    public CommonResponseObject decide(@PathVariable String id, @Valid @RequestBody CommonRequestObject body) {
        PayoutDecisionRequest r = requestMapper.requireRequestObject(body, PayoutDecisionRequest.class);
        return CommonResponseObject.success(MoneyResponses.payout(payouts.decide(CallerContext.tenant(), CallerContext.userId(), id,
                EnumParser.parse(PayoutUseCase.Decision.class, r.decision(), "decision"), r.note())));
    }
}
