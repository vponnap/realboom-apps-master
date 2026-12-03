package com.railcab.wallet.application;

import com.railcab.wallet.application.port.WalletReadPort;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * Reads back the SALE journals of some events, so Rider_FranchiseService can compare its ledger with what Wallet booked before it
 * stops writing the ledger (docs/OPERATING_MODEL_DESIGN.md, section 6, part 4d). At most {@link WalletApplicationConstants#MAX_SALE_LOOKUPS}
 * events a call; the organization is the caller's.
 */
@Service
public class SaleLookupService {

    private final WalletReadPort read;

    public SaleLookupService(WalletReadPort read) {
        this.read = read;
    }

    public List<WalletReadPort.SaleRecord> sales(String tenantId, List<String> eventIds) {
        if (eventIds == null || eventIds.isEmpty() || eventIds.size() > WalletApplicationConstants.MAX_SALE_LOOKUPS) {
            throw Inputs.invalid("eventIds must have between 1 and " + WalletApplicationConstants.MAX_SALE_LOOKUPS + " entries");
        }
        Set<String> ids = new LinkedHashSet<>();
        for (String id : eventIds) {
            ids.add(Inputs.required(id, "eventId"));
        }
        return read.sales(tenantId, ids);
    }

    /**
     * The SALE journals posted in [from, to) (at most {@link WalletApplicationConstants#MAX_SALE_WINDOW}), oldest first, one page of
     * at most {@link WalletApplicationConstants#MAX_SALE_WINDOW_PAGE}; a page shorter than {@code size} is the last.
     */
    public List<WalletReadPort.SaleRecord> salesPostedBetween(String tenantId, Instant from, Instant to, int page,
                                                              int size) {
        if (from == null || to == null || !from.isBefore(to)) {
            throw Inputs.invalid("from must be before to");
        }
        if (Duration.between(from, to).compareTo(WalletApplicationConstants.MAX_SALE_WINDOW) > 0) {
            throw Inputs.invalid("The window may cover at most " + WalletApplicationConstants.MAX_SALE_WINDOW.toDays() + " days");
        }
        if (page < 0 || size < 1 || size > WalletApplicationConstants.MAX_SALE_WINDOW_PAGE) {
            throw Inputs.invalid("page must be 0 or more and size between 1 and " + WalletApplicationConstants.MAX_SALE_WINDOW_PAGE);
        }
        return read.salesPostedBetween(tenantId, from, to, size, (long) page * size);
    }
}
