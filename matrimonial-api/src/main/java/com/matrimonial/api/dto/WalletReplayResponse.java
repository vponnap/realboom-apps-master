package com.matrimonial.api.dto;

import java.util.List;
import java.util.Map;

/**
 * Per-item report of a wallet replay.
 *
 * @param dryRun  true when nothing was sent to the wallet
 * @param summary count of items per status
 * @param items   one entry per id asked for (referrals: one per referral row of the user)
 */
public record WalletReplayResponse(boolean dryRun, Map<String, Long> summary, List<Item> items) {

    /** Outcome of one item. */
    public enum Status {
        /** Dry run: this call would be made. */
        WOULD_POST,
        /** The wallet accepted a new posting. */
        POSTED,
        /** The wallet already had this posting (replayed=true): nothing was added. */
        ALREADY_POSTED,
        /** Nothing owed or not eligible (see detail). */
        SKIPPED,
        /** The wallet knows this key with a different request: it was probably posted earlier; investigate, nothing was added. */
        CONFLICT,
        /** The wallet refused or was unreachable; nothing was added, safe to retry. */
        FAILED
    }

    /**
     * @param kind          OFFLINE_COLLECTION or REFERRAL_REWARD
     * @param id            profile id (collection) or referral id (reward)
     * @param idempotencyKey the wallet key the posting uses
     * @param status        outcome
     * @param call          the wallet call, e.g. {@code POST /internal/offline-collections collector=.. amount=..}
     * @param journalId     wallet journal id when known
     * @param detail        reason or error
     */
    public record Item(String kind, String id, String idempotencyKey, Status status, String call, String journalId,
                       String detail) {
    }
}
