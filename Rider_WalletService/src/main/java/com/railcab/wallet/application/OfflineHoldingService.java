package com.railcab.wallet.application;

import com.railcab.wallet.application.port.WalletReadPort;
import com.railcab.wallet.application.port.WalletReadPort.OfflineHolding;
import com.railcab.wallet.application.view.PageResult;
import java.util.Locale;
import org.springframework.stereotype.Service;

/**
 * The offline sales cash each agent still holds (R-17): per agent and application, what their offline sales collected and what
 * they handed over. Always for the caller's organization; paged with the usual caps.
 */
@Service
public class OfflineHoldingService {

    private final WalletReadPort read;

    public OfflineHoldingService(WalletReadPort read) {
        this.read = read;
    }

    /**
     * @param appCode  one application, or blank for all
     * @param heldOnly true to leave out agents who handed everything over
     */
    public PageResult<OfflineHolding> holdings(String tenantId, String appCode, Boolean heldOnly, Integer page, Integer size) {
        String tenant = Inputs.required(tenantId, "tenantId");
        String app = appCode == null || appCode.isBlank() ? null : appCode.trim().toUpperCase(Locale.ROOT);
        WalletQueryService.Paging paging = WalletQueryService.Paging.of(page, size);
        return read.offlineHoldings(tenant, app, heldOnly == null || heldOnly, paging.page(), paging.size());
    }
}
