package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.application.WalletQueryService;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/**
 * Customer self-service (any signed-in user, any app). The wallet is found by the token's subject only; no user id
 * is ever taken from the request.
 */
@RestController
@RequestMapping(ME_BASE)
@Tag(name = "Customer wallet", description = "The caller's own wallet (identity = JWT sub)")
public class CustomerWalletController {

    private final WalletQueryService queries;

    public CustomerWalletController(WalletQueryService queries) {
        this.queries = queries;
    }

    @Operation(summary = "My wallet", description = "Balance, held amount and per-app totals (zero when no account yet).")
    @GetMapping
    public CommonResponseObject me() {
        CallerIdentity caller = CurrentUser.requireUser();
        return CommonResponseObject.success(queries.walletOf(caller.tenantId(), caller.userId()));
    }

    @Operation(summary = "My transactions", description = "Entries of my wallet. X-Application-Code (if it is one of "
            + "the token's apps) only defaults the app filter; it never limits the balance.")
    @GetMapping("/transactions")
    public CommonResponseObject transactions(@RequestParam(required = false) String app,
                                             @RequestParam(required = false) String direction,
                                             @RequestParam(required = false) String type,
                                             @RequestParam(required = false) String from,
                                             @RequestParam(required = false) String to,
                                             @RequestParam(defaultValue = DEFAULT_PAGE) Integer page,
                                             @RequestParam(defaultValue = DEFAULT_SIZE) Integer size,
                                             @RequestHeader(name = APPLICATION_CODE_HEADER, required = false)
                                             String callerApp) {
        CallerIdentity caller = CurrentUser.requireUser();
        String appFilter = WebInputs.blankToNull(app);
        if (appFilter == null && callerApp != null && caller.hasApp(callerApp.trim())) {
            appFilter = callerApp.trim();
        }
        return CommonResponseObject.success(queries.myTransactions(caller, appFilter, direction, type,
                WebInputs.window(from, to), WebInputs.paging(page, size)));
    }

    @Operation(summary = "One of my transactions", description = "Journal with entries, lots and allocations; 404 "
            + "unless I am its subject.")
    @GetMapping("/transactions/{journalId}")
    public CommonResponseObject transaction(@PathVariable String journalId) {
        return CommonResponseObject.success(queries.myJournal(CurrentUser.requireUser(), journalId));
    }
}
