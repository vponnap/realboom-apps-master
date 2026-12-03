package com.railcab.wallet.domain.port;

import com.railcab.wallet.domain.model.Money;

import java.time.Instant;
import java.util.List;

/** Reads the ledger for situations worth an alert. */
public interface AlertSignals {

    /** An agent whose float is low. */
    record LowFloat(String accountId, String ownerId, String appCode, Money balance) {
    }

    /** A large posting. */
    record LargePosting(String journalId, String journalType, String appCode, Money amount, Instant postedAt) {
    }

    /** The latest failed ledger check. */
    record FailedCheck(String runId, int mismatches, Instant at) {
    }

    /** Active agent floats of an organization below {@code threshold}, lowest first, at most {@code limit}. */
    List<LowFloat> lowFloats(String tenantId, Money threshold, int limit);

    /** Postings of an organization after {@code since} (exclusive) of at least {@code threshold}, oldest first. */
    List<LargePosting> largePostings(String tenantId, Instant since, Money threshold, int limit);

    /** The latest failed ledger check at or after {@code since}, if any. */
    java.util.Optional<FailedCheck> failedCheckSince(Instant since);

    /** Events that could not be delivered and were given up. */
    long undeliveredEvents();
}
