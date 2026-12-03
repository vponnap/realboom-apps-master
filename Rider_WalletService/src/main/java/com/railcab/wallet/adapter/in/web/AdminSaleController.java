package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.common.money.LedgerCurrency;
import com.railcab.wallet.common.money.MoneyAmount;
import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.OfflineHoldingService;
import com.railcab.wallet.application.SaleUseCase;
import com.railcab.wallet.application.port.WalletReadPort;
import com.railcab.wallet.application.view.PageResult;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/**
 * Staff recording of sales cash (privilege WALLET_OFFLINE_HANDOVER_CREATE at the gateway): an agent who collected sales in cash
 * (the matrimony success fee) hands it to the organization, and the cash each agent still holds (WALLET_OFFLINE_SALES_HELD_LIST). The staff member is taken from the token, the organization too.
 */
@RestController
@RequestMapping(ADMIN_BASE + "/sales")
@Tag(name = "Sales (admin)", description = "Offline sales cash handed over by agents")
public class AdminSaleController {

    private final SaleUseCase sales;
    private final OfflineHoldingService holdings;

    public AdminSaleController(SaleUseCase sales, OfflineHoldingService holdings) {
        this.sales = sales;
        this.holdings = holdings;
    }

    @Operation(summary = "Offline sales cash held per agent (privilege WALLET_OFFLINE_SALES_HELD_LIST)",
            description = "Per agent and application: collected (their offline sales), handedOver, held and lastMovedAt; most held "
                    + "first. appCode optional; heldOnly (default true) leaves out agents who handed everything over. The "
                    + "organization is the caller's.")
    @GetMapping("/offline-holdings")
    public CommonResponseObject offlineHoldings(@RequestParam(required = false) String appCode,
                                                @RequestParam(required = false) Boolean heldOnly,
                                                @RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer size) {
        PageResult<WalletReadPort.OfflineHolding> result = holdings.holdings(CurrentUser.requireUser().tenantId(), appCode, heldOnly, page, size);
        return CommonResponseObject.success(PageResult.of(result.content().stream().map(h -> new OfflineHoldingView(h.collectorUserId(),
                h.appCode(), LedgerCurrency.amount(h.collected()), LedgerCurrency.amount(h.handedOver()),
                LedgerCurrency.amount(h.held()), h.lastMovedAt())).toList(), result.page(), result.size(),
                result.totalElements()));
    }

    /** One agent's offline sales cash for one application, as the API answers it (amounts are {code, value}). */
    record OfflineHoldingView(String collectorUserId, String appCode, MoneyAmount collected, MoneyAmount handedOver,
                              MoneyAmount held, java.time.Instant lastMovedAt) {
    }

    @Operation(summary = "Record cash an agent collected for sales as handed over (OFFLINE_SALE_HANDOVER)",
            description = "Requires Idempotency-Key (one per receipt). Dr the app's received cash / Cr its offline sales cash; "
                    + "INSUFFICIENT_BALANCE when it is more than the offline sales cash held.")
    @RequiresIdempotencyKey
    @PostMapping("/offline-handovers")
    public CommonResponseObject offlineHandover(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                                @Valid @RequestBody WalletRequests.OfflineHandoverRequest body) {
        return CommonResponseObject.success(sales.offlineHandover(CurrentUser.requireUser(), key, CurrentUser.correlationId(),
                body.collectorUserId(), body.appCode(), WireAmount.parse(body.amount()), body.reference(), body.note()));
    }
}
