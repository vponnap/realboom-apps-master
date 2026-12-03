package com.railcab.wallet.application;

import com.railcab.wallet.domain.model.Money;

import java.util.EnumSet;
import java.util.Set;

/**
 * Reads one share of a sale request in either shape into a checked {@link PostingService.SaleLine}
 * (docs/WALLET_API_CONTRACT.md, "/internal/sales v2"). The v1 shape names a commission role ({@code party}) and the person
 * ({@code userId}): a person's share goes to their spendable wallet, exactly as before. The v2 shape names the kind of party
 * ({@code partyType}) and its id ({@code partyId}), so a share can also go to an agent's or a franchise's payable earnings; its
 * {@code party} is optional and is derived from the type when absent. Pure: no state, no I/O.
 */
public final class SaleShares {

    /** Party types whose share is always the app's own system account and never names anyone. */
    private static final Set<WalletCommands.SharePartyType> SYSTEM_TYPES = EnumSet.of(WalletCommands.SharePartyType.PLATFORM,
            WalletCommands.SharePartyType.TAX, WalletCommands.SharePartyType.CUSTOMER_POOL);

    private SaleShares() {
    }

    /**
     * @param share the share as requested
     * @return the checked line: role, party type, party id (null when unknown) and a positive amount
     * @throws com.railcab.wallet.domain.WalletDomainException VALIDATION_ERROR for a share with neither shape, a USER share with
     *                                                         no role, an id on a system share, or a role that contradicts the type
     */
    public static PostingService.SaleLine line(WalletCommands.SaleShare share) {
        if (share == null) {
            throw Inputs.invalid("Every share needs a party");
        }
        Money amount = Inputs.positiveAmount(share.amount());
        String id = share.partyId() == null || share.partyId().isBlank() ? null : share.partyId().trim();
        if (share.partyType() == null) {
            if (share.party() == null) {
                throw Inputs.invalid("Every share needs a party or a partyType");
            }
            return new PostingService.SaleLine(share.party(), id, amount);
        }
        WalletCommands.SharePartyType type = share.partyType();
        if (SYSTEM_TYPES.contains(type) && id != null) {
            throw Inputs.invalid("A " + type + " share names no partyId");
        }
        WalletCommands.SaleParty role = share.party() != null ? share.party() : defaultRole(type);
        if (role == null) {
            throw Inputs.invalid("A USER share names its role in party (OWNER, AGENT, REFERRER or MEMBER_CASHBACK)");
        }
        if (!agrees(role, type)) {
            throw Inputs.invalid("party " + role + " does not go with partyType " + type);
        }
        return new PostingService.SaleLine(role, id, amount, type);
    }

    /**
     * @param party a v1 role
     * @return the party type the v1 shape always meant: a person's role goes to their wallet (USER)
     */
    public static WalletCommands.SharePartyType legacyType(WalletCommands.SaleParty party) {
        return switch (party) {
            case PLATFORM -> WalletCommands.SharePartyType.PLATFORM;
            case TAX -> WalletCommands.SharePartyType.TAX;
            case CUSTOMER_POOL -> WalletCommands.SharePartyType.CUSTOMER_POOL;
            case PROVIDER -> WalletCommands.SharePartyType.PROVIDER;
            case OWNER, AGENT, REFERRER, MEMBER_CASHBACK -> WalletCommands.SharePartyType.USER;
        };
    }

    private static WalletCommands.SaleParty defaultRole(WalletCommands.SharePartyType type) {
        return switch (type) {
            case FRANCHISE -> WalletCommands.SaleParty.OWNER;
            case AGENT -> WalletCommands.SaleParty.AGENT;
            case PROVIDER -> WalletCommands.SaleParty.PROVIDER;
            case PLATFORM -> WalletCommands.SaleParty.PLATFORM;
            case TAX -> WalletCommands.SaleParty.TAX;
            case CUSTOMER_POOL -> WalletCommands.SaleParty.CUSTOMER_POOL;
            case USER -> null;
        };
    }

    /** A system or provider role goes only with its own type; a person's role goes with USER, AGENT or FRANCHISE. */
    private static boolean agrees(WalletCommands.SaleParty role, WalletCommands.SharePartyType type) {
        return switch (role) {
            case PLATFORM, TAX, CUSTOMER_POOL, PROVIDER -> legacyType(role) == type;
            case OWNER, AGENT, REFERRER, MEMBER_CASHBACK -> type == WalletCommands.SharePartyType.USER
                    || type == WalletCommands.SharePartyType.AGENT || type == WalletCommands.SharePartyType.FRANCHISE;
        };
    }
}
