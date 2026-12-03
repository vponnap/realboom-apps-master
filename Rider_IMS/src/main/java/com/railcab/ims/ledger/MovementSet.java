package com.railcab.ims.ledger;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Groups the one-or-more {@link Movement} rows posted atomically by a single API call (§9.2 "Post
 * one or more balanced movements atomically") and carries the {@code Idempotency-Key} so a repeated
 * call returns the original result with no duplicate side effect (§9.1, FR-INT-003).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MovementSet {
    private String id;
    private String idempotencyKey;
    private Instant postedAt;
    private String actorId;

    /** Set when this set is itself a reversal (BR-001) — the original set it compensates. */
    private String reversalOfSetId;
}
