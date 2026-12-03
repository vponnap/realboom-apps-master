package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.SaleUseCase;
import com.railcab.wallet.application.WalletCommands;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Instant;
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
 * One sale of any request type with every party's share, as one SALE journal (docs/OPERATING_MODEL_DESIGN.md, section 6).
 * Service token and organization required; booked by Rider_FranchiseService, which knows the plan and the people.
 */
@RestController
@RequestMapping(INTERNAL_BASE + "/sales")
@Tag(name = "Sales (internal)", description = "One journal per sale with every party's share (service token only)")
public class InternalSaleController {

    private final SaleUseCase sales;
    private final com.railcab.wallet.application.SaleLookupService lookups;

    public InternalSaleController(SaleUseCase sales, com.railcab.wallet.application.SaleLookupService lookups) {
        this.lookups = lookups;
        this.sales = sales;
    }

    @Operation(summary = "Book a sale with every party's share (SALE)",
            description = "The source (WALLET payer, GATEWAY, or CASH kept by the provider) pays; the gross passes through the app's "
                    + "sales account to revenue, tax payable, customer pool, each person's wallet and the provider's earnings (dues "
                    + "recovered first). The shares must add up to the gross. Once per event id (409 under another key); "
                    + "INSUFFICIENT_BALANCE or ACCOUNT_FROZEN for a wallet payer who cannot pay.")
    @RequiresIdempotencyKey
    @PostMapping
    public CommonResponseObject sale(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                     @Valid @RequestBody WalletRequests.SaleRequest body) {
        return CommonResponseObject.success(sales.sale(CurrentUser.require(), key, CurrentUser.correlationId(),
                new WalletCommands.Sale(body.appCode(), body.requestType(), body.eventId(), WireAmount.parse(body.gross()), body.source(),
                        body.payerUserId(), body.shares().stream().map(s -> s.toCommand(WireAmount.parse(s.amount()))).toList(),
                        body.eventType(), body.channel())));
    }

    @Operation(summary = "Settle a pending sale: its money arrived (SALE_SETTLEMENT)",
            description = "Called by Rider_PaymentService when the gateway payment is captured, and by the cash handover for a cash "
                    + "sale. Every earnings share the sale parked in a pending account moves to its payable account in one journal. "
                    + "Idempotent on the key (use sale-settle:<eventId>) and on the sale: a settled sale (or one booked settled) "
                    + "answers again with replayed=true. 404 when no sale was booked for the event; 409 SALE_NOT_PENDING when it "
                    + "was cancelled.")
    @RequiresIdempotencyKey
    @PostMapping("/{eventId}/settle")
    public CommonResponseObject settle(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                       @PathVariable String eventId) {
        return CommonResponseObject.success(sales.settle(CurrentUser.require(), key, CurrentUser.correlationId(), eventId));
    }

    @Operation(summary = "Cancel a pending sale: its money will never arrive (REVERSAL)",
            description = "The whole sale is reversed and its settlement becomes CANCELLED (the event id is free again). Idempotent "
                    + "on the key (use sale-cancel:<eventId>) and on the sale. 409 SALE_NOT_PENDING for a settled sale: refund it "
                    + "through /refunds instead.")
    @RequiresIdempotencyKey
    @PostMapping("/{eventId}/cancel")
    public CommonResponseObject cancel(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                       @PathVariable String eventId, @Valid @RequestBody WalletRequests.SaleCancelRequest body) {
        return CommonResponseObject.success(sales.cancel(CurrentUser.require(), key, CurrentUser.correlationId(), eventId, body.reason()));
    }

    @Operation(summary = "Give back all or part of a booked sale after a refund (SALE_REFUND)",
            description = "Each party's part (shared in proportion by Rider_FranchiseService) is taken back from the account the sale "
                    + "credited and returned to the sale's source (gateway clearing, offline sales cash, or the payer's wallet). The parts "
                    + "must add up to the amount. 404 when the sale was not booked; VALIDATION_ERROR for a CASH sale or more than is left; "
                    + "INSUFFICIENT_BALANCE when a person already spent their share. Idempotent on the key (use sale-refund:<refundEventId>).")
    @RequiresIdempotencyKey
    @PostMapping("/refunds")
    public CommonResponseObject refund(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                       @Valid @RequestBody WalletRequests.SaleRefundRequest body) {
        return CommonResponseObject.success(sales.saleRefund(CurrentUser.require(), key, CurrentUser.correlationId(),
                new WalletCommands.SaleRefund(body.appCode(), body.saleEventId(), body.refundEventId(), WireAmount.parse(body.amount()),
                        body.shares().stream().map(s -> s.toCommand(WireAmount.parse(s.amount()))).toList())));
    }

    @Operation(summary = "Record cash an agent collected for sales as handed over (OFFLINE_SALE_HANDOVER)",
            description = "Dr the app's received cash / Cr its offline sales cash. INSUFFICIENT_BALANCE when it is more than the offline "
                    + "sales cash held. Idempotent on the key (use the handover receipt).")
    @RequiresIdempotencyKey
    @PostMapping("/offline-handovers")
    public CommonResponseObject offlineHandover(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                                @Valid @RequestBody WalletRequests.OfflineHandoverRequest body) {
        return CommonResponseObject.success(sales.offlineHandover(CurrentUser.require(), key, CurrentUser.correlationId(),
                body.collectorUserId(), body.appCode(), WireAmount.parse(body.amount()), body.reference(), body.note()));
    }

    @Operation(summary = "Read back the SALE journals of some events (at most 100)",
            description = "For comparing the franchise ledger with Wallet: each booked sale's request type, status, gross and shares. An "
                    + "event that was not booked is simply absent.")
    @PostMapping("/lookups")
    public CommonResponseObject lookups(@Valid @RequestBody WalletRequests.SaleLookupRequest body) {
        return CommonResponseObject.success(lookups.sales(CurrentUser.require().tenantId(), body.eventIds()));
    }

    @Operation(summary = "List the SALE journals posted in a window (at most 2 days, 500 a page)",
            description = "For Rider_FranchiseService's nightly reconciliation: the organization's SALE journals posted in [from, to), "
                    + "oldest first, with request type, status, gross and shares. A page shorter than size is the last.")
    @GetMapping("/lookups")
    public CommonResponseObject salesPostedBetween(@RequestParam Instant from,
                                                   @RequestParam Instant to,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "500") int size) {
        return CommonResponseObject.success(lookups.salesPostedBetween(CurrentUser.require().tenantId(), from, to, page, size));
    }
}
