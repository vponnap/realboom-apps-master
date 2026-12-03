package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.application.InternalWalletUseCase;
import com.railcab.wallet.application.WalletCommands;
import com.railcab.wallet.application.WalletQueryService;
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
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/**
 * Service-to-service endpoints for app backends ({@code /api/v1/wallet/internal/**}, service token only; see the
 * internal security chain). Every value-moving call requires an Idempotency-Key.
 */
@RestController
@RequestMapping(INTERNAL_BASE)
@Tag(name = "Internal wallet", description = "Consume, ride settlements, holds, refunds, grants, purchases, agent links (service token only)")
public class InternalWalletController {

    private final InternalWalletUseCase internal;
    private final WalletQueryService queries;

    public InternalWalletController(InternalWalletUseCase internal, WalletQueryService queries) {
        this.internal = internal;
        this.queries = queries;
    }

    @Operation(summary = "A user's wallet balance")
    @GetMapping("/users/{userId}/balance")
    public CommonResponseObject balance(@PathVariable String userId) {
        CallerIdentity service = CurrentUser.require();
        return CommonResponseObject.success(queries.walletOf(service.tenantId(), userId));
    }

    @Operation(summary = "Spend credits (CONSUME)")
    @RequiresIdempotencyKey
    @PostMapping("/consume")
    public CommonResponseObject consume(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                        @Valid @RequestBody WalletRequests.ConsumeRequest body) {
        return CommonResponseObject.success(internal.consume(CurrentUser.require(), key, CurrentUser.correlationId(),
                new WalletCommands.Consume(body.userId(), body.appCode(), WireAmount.parse(body.amount()), body.referenceType(),
                        body.referenceId(), body.description())));
    }

    @Operation(summary = "Settle a finished ride from the rider's wallet (RIDE_SETTLEMENT)",
            description = "One journal: the fare leaves the payer's wallet, the fare minus platformFee reaches the payee's "
                    + "wallet and platformFee reaches the app's revenue.")
    @RequiresIdempotencyKey
    @PostMapping("/ride-settlements")
    public CommonResponseObject settleRide(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                           @Valid @RequestBody WalletRequests.RideSettlementRequest body) {
        return CommonResponseObject.success(internal.settleRide(CurrentUser.require(), key, CurrentUser.correlationId(),
                new WalletCommands.RideSettlement(body.payerUserId(), body.payeeUserId(), body.appCode(), WireAmount.parse(body.amount()),
                        WireAmount.parse(body.platformFee()), body.referenceType(), body.referenceId(), body.description(),
                        Boolean.TRUE.equals(body.payeeToEarnings()))));
    }

    @Operation(summary = "Reserve credits (HOLD)")
    @RequiresIdempotencyKey
    @PostMapping("/holds")
    public CommonResponseObject openHold(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                         @Valid @RequestBody WalletRequests.HoldRequest body) {
        return CommonResponseObject.success(internal.openHold(CurrentUser.require(), key, CurrentUser.correlationId(),
                new WalletCommands.OpenHold(body.userId(), body.appCode(), WireAmount.parse(body.amount()), body.referenceType(),
                        body.referenceId(), body.ttlSeconds())));
    }

    @Operation(summary = "Capture a hold (the rest goes back to the wallet)")
    @RequiresIdempotencyKey
    @PostMapping("/holds/{holdId}/capture")
    public CommonResponseObject capture(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                        @PathVariable String holdId,
                                        @Valid @RequestBody WalletRequests.CaptureRequest body) {
        return CommonResponseObject.success(internal.capture(CurrentUser.require(), key, CurrentUser.correlationId(),
                holdId, WireAmount.parse(body.amount())));
    }

    @Operation(summary = "Release a hold")
    @RequiresIdempotencyKey
    @PostMapping("/holds/{holdId}/release")
    public CommonResponseObject release(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                        @PathVariable String holdId) {
        return CommonResponseObject.success(internal.release(CurrentUser.require(), key, CurrentUser.correlationId(),
                holdId));
    }

    @Operation(summary = "Refund (part of) a CONSUME or HOLD_CAPTURE")
    @RequiresIdempotencyKey
    @PostMapping("/refunds")
    public CommonResponseObject refund(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                       @Valid @RequestBody WalletRequests.RefundRequest body) {
        return CommonResponseObject.success(internal.refund(CurrentUser.require(), key, CurrentUser.correlationId(),
                new WalletCommands.Refund(body.originalJournalId(), WireAmount.parse(body.amount()), body.reason())));
    }

    @Operation(summary = "Grant credits to a customer from an app backend (ADMIN_GRANT, initiated by SERVICE)",
            description = "The app must be enabled and allowed to issue credits (canIssue).")
    @RequiresIdempotencyKey
    @PostMapping("/grants")
    public CommonResponseObject grant(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                      @Valid @RequestBody WalletRequests.ServiceGrantRequest body) {
        return CommonResponseObject.success(internal.grant(CurrentUser.require(), key, CurrentUser.correlationId(),
                new WalletCommands.ServiceGrant(body.userId(), body.appCode(), WireAmount.parse(body.amount()), body.reason(),
                        body.referenceType(), body.referenceId())));
    }

    @Operation(summary = "Carry a user's old balance over from another system (OPENING_BALANCE, initiated by SERVICE)",
            description = "Dr the app's opening-balance clearing account / Cr the user's wallet, new lot, no commission. "
                    + "Idempotent on the key; a second opening balance for the same user and app under another key is "
                    + "409 IDEMPOTENCY_CONFLICT. Amount must be positive; 409 APP_NOT_ENABLED for a disabled app. "
                    + "Reversible only through an admin reversal.")
    @RequiresIdempotencyKey
    @PostMapping("/opening-balances")
    public CommonResponseObject openingBalance(
            @RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
            @Valid @RequestBody WalletRequests.OpeningBalanceRequest body) {
        return CommonResponseObject.success(internal.openingBalance(CurrentUser.require(), key,
                CurrentUser.correlationId(), new WalletCommands.OpeningBalance(body.userId(), body.appCode(),
                        WireAmount.parse(body.amount()), body.sourceSystem(), body.sourceRef())));
    }

    @Operation(summary = "Credit a refund of a payment taken outside the wallet (REFUND_CREDIT, initiated by SERVICE)",
            description = "Dr the app's refund clearing account / Cr the user's wallet, new lot. Idempotent on the key "
                    + "(use the refund id); not gated by the purchase switch. 409 APP_NOT_ENABLED for a disabled app.")
    @RequiresIdempotencyKey
    @PostMapping("/refund-credits")
    public CommonResponseObject refundCredit(
            @RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
            @Valid @RequestBody WalletRequests.RefundCreditRequest body) {
        return CommonResponseObject.success(internal.refundCredit(CurrentUser.require(), key,
                CurrentUser.correlationId(), new WalletCommands.RefundCredit(body.userId(), body.appCode(),
                        WireAmount.parse(body.amount()), body.paymentId(), body.refundId())));
    }

    @Operation(summary = "Credit the shares of a franchise event to the people they belong to (FRANCHISE_COMMISSION, initiated by SERVICE)",
            description = "Dr the app's commission expense / Cr each recipient's wallet, a new lot each, in one journal. Idempotent on the "
                    + "key (use the franchise ledger's event id); one credit per event. 409 APP_NOT_ENABLED for a disabled app.")
    @RequiresIdempotencyKey
    @PostMapping("/franchise-commissions")
    public CommonResponseObject franchiseCommission(
            @RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
            @Valid @RequestBody WalletRequests.FranchiseCommissionRequest body) {
        return CommonResponseObject.success(internal.franchiseCommission(CurrentUser.require(), key,
                CurrentUser.correlationId(), new WalletCommands.FranchiseCommission(body.appCode(), body.franchiseId(), body.eventId(),
                        body.shares().stream().map(s -> new WalletCommands.FranchiseShare(s.userId(), s.party(), WireAmount.parse(s.amount()), s.planId(), s.planVersion())).toList())));
    }

    @Operation(summary = "Credit an agent's share of their franchise's wallet allocation (FRANCHISE_AGENT_ALLOCATION, initiated by SERVICE)",
            description = "Dr the app's franchise allocation account / Cr the agent's central wallet, new lot. Idempotent on the key "
                    + "(use FRANCHISE_AGENT:<memberId>); one allocation per membership per organization. 409 APP_NOT_ENABLED for a disabled app.")
    @RequiresIdempotencyKey
    @PostMapping("/franchise-agent-allocations")
    public CommonResponseObject franchiseAgentAllocation(
            @RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
            @Valid @RequestBody WalletRequests.FranchiseAgentAllocationRequest body) {
        return CommonResponseObject.success(internal.franchiseAgentAllocation(CurrentUser.require(), key,
                CurrentUser.correlationId(), new WalletCommands.FranchiseAgentAllocation(body.userId(), body.appCode(),
                        body.franchiseId(), body.memberId(), WireAmount.parse(body.amount()))));
    }

    @Operation(summary = "Record money a staff member collected offline (OFFLINE_COLLECTION, initiated by SERVICE)",
            description = "Debits the collector's cash-in-hand and credits the app's revenue. No customer credits are issued.")
    @RequiresIdempotencyKey
    @PostMapping("/offline-collections")
    public CommonResponseObject offlineCollection(
            @RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
            @Valid @RequestBody WalletRequests.OfflineCashRequest body) {
        return CommonResponseObject.success(internal.recordOfflineCollection(CurrentUser.require(), key,
                CurrentUser.correlationId(), new WalletCommands.OfflineCash(body.collectorUserId(), body.appCode(),
                        WireAmount.parse(body.amount()), body.note(), body.referenceType(), body.referenceId())));
    }

    @Operation(summary = "Confirm collected money was received (OFFLINE_SETTLEMENT, initiated by SERVICE)",
            description = "Moves it out of the collector's cash-in-hand into the organization's received cash; the "
                    + "collector can not settle more than they hold.")
    @RequiresIdempotencyKey
    @PostMapping("/offline-collections/settlements")
    public CommonResponseObject offlineSettlement(
            @RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
            @Valid @RequestBody WalletRequests.OfflineCashRequest body) {
        return CommonResponseObject.success(internal.settleOfflineCollection(CurrentUser.require(), key,
                CurrentUser.correlationId(), new WalletCommands.OfflineCash(body.collectorUserId(), body.appCode(),
                        WireAmount.parse(body.amount()), body.note(), body.referenceType(), body.referenceId())));
    }

    @Operation(summary = "Record a verified credit purchase", description = "409 PURCHASE_DISABLED unless enabled.")
    @RequiresIdempotencyKey
    @PostMapping("/purchases")
    public CommonResponseObject purchase(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                         @Valid @RequestBody WalletRequests.PurchaseRequest body) {
        return CommonResponseObject.success(internal.purchase(CurrentUser.require(), key, CurrentUser.correlationId(),
                new WalletCommands.Purchase(body.userId(), body.appCode(), WireAmount.parse(body.amount()), body.paymentId())));
    }

    @Operation(summary = "Report a customer's agent (kept for old callers; stores nothing, answers the existing ACTIVE link)")
    @PostMapping("/agent-links")
    public CommonResponseObject link(@Valid @RequestBody WalletRequests.AgentLinkRequest body) {
        return CommonResponseObject.success(internal.linkCustomer(CurrentUser.require(),
                new WalletCommands.LinkCustomer(body.customerUserId(), body.agentUserId(), body.appCode(),
                        body.source())));
    }

    @Operation(summary = "Report a customer activation (kept for old callers; the wallet pays no commission and answers null)")
    @RequiresIdempotencyKey
    @PostMapping("/agent-activations")
    public CommonResponseObject activation(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                           @Valid @RequestBody WalletRequests.ActivationRequest body) {
        return CommonResponseObject.success(internal.activation(CurrentUser.require(), key,
                CurrentUser.correlationId(),
                new WalletCommands.Activation(body.customerUserId(), body.appCode(), body.referenceId())));
    }
}
