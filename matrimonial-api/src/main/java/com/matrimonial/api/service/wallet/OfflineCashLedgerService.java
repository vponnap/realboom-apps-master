package com.matrimonial.api.service.wallet;


import com.matrimonial.api.util.Money;
import com.matrimonial.api.config.WalletProperties;
import com.matrimonial.api.service.sales.MatrimonySalesJournalService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;


/**
 * Keeps the money a staff member collects offline in the RealBoom wallet ledger, so cash held by each collector is
 * traceable from the first step. The onboarding itself is never blocked by the ledger: the payment record in this
 * service is the source of truth, and the wallet call is idempotent (one key per profile), so a failure is logged with
 * its key and can simply be posted again.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OfflineCashLedgerService {

    private final WalletClient walletClient;
    private final WalletProperties properties;
    private final MatrimonySalesJournalService salesJournal;

    /** @return {@code MATRIMONY:OFFLINE_COLLECTION:<profileId>}: the one key a profile's collection is ever posted under */
    public static String idempotencyKey(String profileId) {
        return String.join(WalletConstants.KEY_SEPARATOR, WalletConstants.KEY_PREFIX,
                WalletConstants.OFFLINE_COLLECTION_KEY_PART, profileId);
    }

    /** @return the note the original path sends: {@code "<MODE> collected by <agentUserId>"} */
    public static String collectionNote(Object mode, String collectorUserId) {
        return "%s collected by %s".formatted(mode, collectorUserId);
    }

    /** Posts the collection and lets failures propagate (used by the replay; the wallet answers a repeat with the original journal). */
    public WalletJournal post(String collectorUserId, String profileId, Money amount, String note) {
        return walletClient.recordOfflineCollection(collectorUserId, amount, note,
                WalletConstants.ONBOARDING_FEE_REFERENCE_TYPE, profileId, idempotencyKey(profileId));
    }

    /**
     * Whether the profile's collection was booked as an OFFLINE sale (app.sales-journal) instead: the old journal must then never be
     * posted for it.
     */
    public boolean postedAsSale(String profileId) {
        return salesJournal.hasOfflineSale(profileId);
    }

    /**
     * Posts the collection; never throws. With {@code app.sales-journal.enabled} a new collection is booked as one OFFLINE sale
     * in place of the {@code OFFLINE_COLLECTION} journal, and then this posts nothing here (one collection, one journal). That sale
     * counts as booked only once the franchise service answers {@code SALE_BOOKED}: until then it stays PENDING in the sales outbox
     * and is retried (see {@link MatrimonySalesJournalService#postDue()}), so a franchise service with its journal off never leaves
     * the collection unbooked for good. Off, exactly as before.
     */
    public void recordCollection(String collectorUserId, String profileId, Money amount, String note) {
        if (salesJournal.recordOfflineSale(collectorUserId, profileId, amount)) {
            return;
        }
        String key = idempotencyKey(profileId);
        try {
            post(collectorUserId, profileId, amount, note);
        } catch (RuntimeException e) {
            log.error("WALLET LEDGER NOT POSTED: offline collection of {} by {} for profile {} (app {}) must be posted "
                            + "again (idempotency key {}): {}", amount, collectorUserId, profileId, properties.getAppCode(),
                    key, e.toString());
        }
    }
}
