package com.railcab.franchise.domain.commission;

import com.railcab.franchise.domain.commission.WalletPosting.PartyType;
import com.railcab.franchise.domain.commission.WalletPosting.SaleShare;

/**
 * Turns a ledger entry into the Wallet sale share it is booked as (Wallet sale request v2, docs/FRANCHISE_PLAN.md step 7): the
 * OWNER's share goes to the franchise's own earnings account (party id = the franchise id, D5), the AGENT's to the agent's payable
 * earnings, a referrer's or member's cashback to the person's wallet, the provider's to the provider's earnings and the system
 * shares to the app's system accounts. A share whose reference is only the party's name has no one known: it is sent without a
 * party id and Wallet books it as unassigned, exactly as before. Pure: no state, no I/O.
 */
public final class SaleShares {

    private SaleShares() {
    }

    /** @return the sale share this ledger entry is booked as */
    public static SaleShare of(LedgerEntry entry) {
        return new SaleShare(entry.party(), partyId(entry), entry.amount(), typeOf(entry));
    }

    /** The party id Wallet books the entry's share to, or null when no one is known (unassigned) or the share is the system's. */
    public static String partyId(LedgerEntry entry) {
        PartyType type = typeOf(entry);
        if (type == PartyType.FRANCHISE) {
            return entry.franchiseId();
        }
        if (type == PartyType.PLATFORM || type == PartyType.TAX || type == PartyType.CUSTOMER_POOL) {
            return null;
        }
        return person(entry);
    }

    /** The party type of the entry's share. An OWNER share of a company-run sale (no franchise) stays the person's (USER). */
    public static PartyType typeOf(LedgerEntry entry) {
        return switch (entry.party()) {
            case OWNER -> entry.franchiseId() == null || entry.franchiseId().isBlank() ? PartyType.USER : PartyType.FRANCHISE;
            case AGENT -> PartyType.AGENT;
            case REFERRER, MEMBER_CASHBACK -> PartyType.USER;
            case PROVIDER -> PartyType.PROVIDER;
            case PLATFORM -> PartyType.PLATFORM;
            case TAX -> PartyType.TAX;
            case CUSTOMER_POOL -> PartyType.CUSTOMER_POOL;
        };
    }

    /** The person the entry names, or null when its reference is only the party's own name. */
    public static String person(LedgerEntry entry) {
        String ref = entry.partyRef();
        return ref != null && !ref.isBlank() && !ref.equals(entry.party().name()) ? ref : null;
    }
}
