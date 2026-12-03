package com.railcab.franchise.application;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.railcab.franchise.config.WalletProperties;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.commission.LedgerEntry;
import com.railcab.franchise.domain.commission.LedgerStore;
import com.railcab.franchise.domain.commission.WalletPosting;

/**
 * Sends an event's earnings to the wallet. Only the parties that are people with a wallet are credited (owner, agent, referrer,
 * member cashback); the platform's share and the tax stay in the app's revenue, and the customer pool is paid out on its own
 * schedule. An event that was reversed in the ledger is not credited. A share booked to a role instead of a person (no id was
 * known when it was booked) cannot be credited and is counted, never guessed.
 */
@Service
public class CommissionSettlementService implements CommissionSettlementUseCase {

    private static final Logger log = LoggerFactory.getLogger(CommissionSettlementService.class);

    /** The parties whose share goes to a person's wallet. */
    static final Set<CommissionParty> WALLET_PARTIES = EnumSet.of(CommissionParty.OWNER, CommissionParty.AGENT, CommissionParty.REFERRER,
            CommissionParty.MEMBER_CASHBACK);

    private final LedgerStore ledger;
    private final WalletPosting wallet;
    private final WalletProperties properties;

    public CommissionSettlementService(LedgerStore ledger, WalletPosting wallet, WalletProperties properties) {
        this.ledger = ledger;
        this.wallet = wallet;
        this.properties = properties;
    }

    @Override
    public Result settle(String tenantId, String franchiseId, String eventId, String appCode) {
        if (!properties.enabled()) {
            return new Result(Status.DISABLED, 0, 0);
        }
        List<LedgerEntry> originals = ledger.originalsOfEvent(tenantId, eventId);
        if (ledger.entriesOfEvent(tenantId, eventId).size() != originals.size()) {
            log.info("franchise.settlement.skipped.reversed eventId={}", eventId);
            return new Result(Status.NOTHING_TO_CREDIT, 0, 0);
        }
        int unresolved = 0;
        List<WalletPosting.Share> shares = new java.util.ArrayList<>();
        for (LedgerEntry entry : originals) {
            if (!WALLET_PARTIES.contains(entry.party()) || entry.amount().signum() <= 0) {
                continue;
            }
            if (entry.partyRef() == null || entry.partyRef().isBlank() || entry.partyRef().equals(entry.party().name())) {
                unresolved++;
                log.warn("franchise.settlement.unresolved eventId={} party={}", eventId, entry.party());
                continue;
            }
            shares.add(new WalletPosting.Share(entry.partyRef(), entry.party(), entry.amount(), entry.planId(), entry.planVersion(), entry.currency()));
        }
        if (shares.isEmpty()) {
            return new Result(Status.NOTHING_TO_CREDIT, 0, unresolved);
        }
        wallet.creditShares(tenantId, appCode, franchiseId, eventId, shares);
        return new Result(Status.CREDITED, shares.size(), unresolved);
    }
}
