package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.application.PartnerFloatUseCase;
import com.railcab.wallet.application.WalletCommands;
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
 * Partner float postings for the franchise service and other services (service token only; the gateway blocks
 * {@code /internal/**} for external callers). The organization must be named by the service token's tenant claim or the
 * {@code X-Tenant-Id} header: these paths never fall back to the default organization. Every posting needs an Idempotency-Key.
 */
@RestController
@RequestMapping(INTERNAL_PARTNER_FLOATS)
@Tag(name = "Internal partner float", description = "Debit, credit, top-up and settle a partner float (service token only)")
public class InternalPartnerFloatController {

    private final PartnerFloatUseCase floats;

    public InternalPartnerFloatController(PartnerFloatUseCase floats) {
        this.floats = floats;
    }

    @Operation(summary = "A holder float")
    @GetMapping("/{userId}")
    public CommonResponseObject read(@PathVariable String userId) {
        return CommonResponseObject.success(floats.summary(CurrentUser.require().tenantId(), userId));
    }

    @Operation(summary = "Charge a sale or fee to the float (PARTNER_FLOAT_DEBIT)",
            description = "409 FLOAT_LIMIT_EXCEEDED when it would take the balance below minus the credit limit; 409 ACCOUNT_FROZEN.")
    @RequiresIdempotencyKey
    @PostMapping("/debits")
    public CommonResponseObject debit(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                      @Valid @RequestBody WalletRequests.PartnerFloatMoveRequest body) {
        return CommonResponseObject.success(floats.debit(service(), key, CurrentUser.correlationId(), move(body)));
    }

    @Operation(summary = "Give a fee or sale back to the float (PARTNER_FLOAT_CREDIT)")
    @RequiresIdempotencyKey
    @PostMapping("/credits")
    public CommonResponseObject credit(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                       @Valid @RequestBody WalletRequests.PartnerFloatMoveRequest body) {
        return CommonResponseObject.success(floats.credit(service(), key, CurrentUser.correlationId(), move(body)));
    }

    @Operation(summary = "Top up the float with money received outside the wallet (AGENT_FLOAT_TOPUP)")
    @RequiresIdempotencyKey
    @PostMapping("/top-ups")
    public CommonResponseObject topUp(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                      @Valid @RequestBody WalletRequests.PartnerFloatMoveRequest body) {
        return CommonResponseObject.success(floats.topUp(service(), key, CurrentUser.correlationId(), move(body)));
    }

    @Operation(summary = "Settle the float (PARTNER_FLOAT_SETTLEMENT)",
            description = "direction DEBIT draws the float down (credit limit applies), CREDIT builds it up.")
    @RequiresIdempotencyKey
    @PostMapping("/settlements")
    public CommonResponseObject settle(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                       @Valid @RequestBody WalletRequests.PartnerFloatSettlementRequest body) {
        return CommonResponseObject.success(floats.settlement(service(), key, CurrentUser.correlationId(),
                new WalletCommands.PartnerFloatSettlement(body.userId(), body.appCode(), WireAmount.parse(body.amount()), body.direction(),
                        body.referenceType(), body.referenceId(), body.description())));
    }

    private static CallerIdentity service() {
        return CurrentUser.require();
    }

    private static WalletCommands.PartnerFloatMove move(WalletRequests.PartnerFloatMoveRequest body) {
        return new WalletCommands.PartnerFloatMove(body.userId(), body.appCode(), WireAmount.parse(body.amount()), body.referenceType(),
                body.referenceId(), body.description());
    }
}
