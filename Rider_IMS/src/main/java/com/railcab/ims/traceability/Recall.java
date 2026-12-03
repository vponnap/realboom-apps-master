package com.railcab.ims.traceability;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import com.railcab.ims.enums.ImsEnums.RecallStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * FR-TRC-006: "Manage a recall as a first-class object, with scope, status, tasks, and an evidence
 * pack." Placing a lot under an open recall sets that {@link Lot}'s {@code recallId}, which BR-043
 * hard-blocks from every subsequent movement — task generation and customer notification (the rest
 * of §8.9's trace & recall console) are OUT/RTN-module follow-up work.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class Recall {
    private String id;
    private String reason;
    @Builder.Default
    private Set<String> lotIds = new HashSet<>();
    @Builder.Default
    private RecallStatus status = RecallStatus.OPEN;
    private String openedBy;
    private Instant openedAt;
    private String closedBy;
    private Instant closedAt;
}
