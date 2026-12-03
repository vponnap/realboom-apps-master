package com.railcab.wallet.application.statement;

import com.railcab.wallet.common.money.LedgerCurrency;
import com.railcab.wallet.common.money.MoneyAmount;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.railcab.wallet.application.WalletApplicationConstants.KEY_AMOUNT;
import static com.railcab.wallet.application.WalletApplicationConstants.KEY_FRANCHISE_ID;
import static com.railcab.wallet.application.WalletApplicationConstants.KEY_FRANCHISE_SHARES;
import static com.railcab.wallet.application.WalletApplicationConstants.KEY_PARTY;
import static com.railcab.wallet.application.WalletApplicationConstants.KEY_PARTY_REF;
import static com.railcab.wallet.application.WalletApplicationConstants.KEY_PLAN_ID;
import static com.railcab.wallet.application.WalletApplicationConstants.KEY_PLAN_VERSION;
import static com.railcab.wallet.application.WalletApplicationConstants.KEY_USER_ID;

/**
 * Reads the franchise details out of a FRANCHISE_COMMISSION journal's metadata for ONE recipient: the shares of other people
 * in the same event are never exposed.
 */
final class FranchiseTraceReader {

    private FranchiseTraceReader() {
    }

    /**
     * @param eventId  the franchise ledger event id (the journal's business reference)
     * @param metadata journal metadata, may be null
     * @param ownerId  the account holder
     * @return the holder's trace; its shares are empty for a credit made before shares were recorded
     */
    static StatementView.FranchiseTrace read(String eventId, Map<String, Object> metadata, String ownerId) {
        if (metadata == null) {
            return new StatementView.FranchiseTrace(eventId, null, List.of());
        }
        List<StatementView.Share> shares = new ArrayList<>();
        if (metadata.get(KEY_FRANCHISE_SHARES) instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> share && ownerId != null && ownerId.equals(share.get(KEY_USER_ID))) {
                    shares.add(new StatementView.Share(text(share.get(KEY_PARTY)), text(share.get(KEY_PARTY_REF)),
                            amount(share.get(KEY_AMOUNT)), text(share.get(KEY_PLAN_ID)), integer(share.get(KEY_PLAN_VERSION))));
                }
            }
        }
        return new StatementView.FranchiseTrace(eventId, text(metadata.get(KEY_FRANCHISE_ID)), List.copyOf(shares));
    }

    /** A share amount stored in the journal metadata (a decimal string) as {code, value} in the ledger currency. */
    private static MoneyAmount amount(Object value) {
        String text = text(value);
        try {
            return text == null || text.isBlank() ? null : LedgerCurrency.amount(new java.math.BigDecimal(text.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String text(Object value) {
        return value == null ? null : value.toString();
    }

    private static Integer integer(Object value) {
        return value instanceof Number n ? Integer.valueOf(n.intValue()) : null;
    }
}
