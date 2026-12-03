package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.application.PayoutUseCase;
import com.railcab.wallet.application.WalletQueryService;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/**
 * Read-only view of an agent's (AGENT_EARNINGS) or a franchise's (FRANCHISE_EARNINGS) earnings for Rider_FranchiseService, which
 * shows them on "my earnings" and "my payouts" after checking that the signed-in person may see that owner. Service token only; the
 * organization must be named (token claim or X-Tenant-Id, else 400 TENANT_REQUIRED). The wallet is the only ledger of this money.
 */
@RestController
@RequestMapping(INTERNAL_EARNINGS)
@Tag(name = "Earnings (internal)", description = "Agent and franchise earnings balances, entries and payouts (service token only)")
public class InternalEarningsController {

    private final PayoutUseCase payouts;
    private final WalletQueryService queries;

    public InternalEarningsController(PayoutUseCase payouts, WalletQueryService queries) {
        this.payouts = payouts;
        this.queries = queries;
    }

    @Operation(summary = "Settled, pending, reserved and available earnings of an agent or a franchise")
    @GetMapping("/{ownerType}/{ownerId}/balance")
    public CommonResponseObject balance(@PathVariable String ownerType, @PathVariable String ownerId) {
        CallerIdentity service = CurrentUser.require();
        return CommonResponseObject.success(payouts.earningsBalance(service.tenantId(), ownerType, ownerId));
    }

    @Operation(summary = "Entries of the earnings account, newest first",
            description = "state=AVAILABLE (default) reads the payable account, state=PENDING its pending twin (sales whose money has not "
                    + "arrived yet). from/to are ISO dates or instants.")
    @GetMapping("/{ownerType}/{ownerId}/entries")
    public CommonResponseObject entries(@PathVariable String ownerType, @PathVariable String ownerId,
                                        @RequestParam(required = false) String state, @RequestParam(required = false) String app,
                                        @RequestParam(required = false) String from, @RequestParam(required = false) String to,
                                        @RequestParam(defaultValue = DEFAULT_PAGE) Integer page,
                                        @RequestParam(defaultValue = DEFAULT_SIZE) Integer size) {
        CallerIdentity service = CurrentUser.require();
        return CommonResponseObject.success(queries.earningsEntries(service.tenantId(), ownerType, ownerId, pending(state),
                WebInputs.blankToNull(app), WebInputs.window(from, to), WebInputs.paging(page, size)));
    }

    @Operation(summary = "Payouts of an agent or a franchise, newest first")
    @GetMapping("/{ownerType}/{ownerId}/payouts")
    public CommonResponseObject payouts(@PathVariable String ownerType, @PathVariable String ownerId,
                                        @RequestParam(defaultValue = DEFAULT_PAGE) Integer page,
                                        @RequestParam(defaultValue = DEFAULT_SIZE) Integer size) {
        CallerIdentity service = CurrentUser.require();
        return CommonResponseObject.success(payouts.ownerPayouts(service.tenantId(), ownerType, ownerId, WebInputs.paging(page, size)));
    }

    private static boolean pending(String state) {
        String value = WebInputs.blankToNull(state);
        if (value == null || EARNINGS_STATE_AVAILABLE.equalsIgnoreCase(value)) {
            return false;
        }
        if (EARNINGS_STATE_PENDING.equalsIgnoreCase(value)) {
            return true;
        }
        throw com.railcab.wallet.application.Inputs.invalid("state must be AVAILABLE or PENDING");
    }
}
