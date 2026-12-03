package com.matrimonial.api.dto.engagement;

import com.matrimonial.api.domain.franchise.ProposalStage;

import java.util.List;
import java.util.Map;

/**
 * Where the broker-led proposals of a period stand, for a franchise person (their franchises) or HQ (the whole organization). The funnel
 * counts how far each proposal got, judged by where it stands now (a proposal that ended is counted up to the point it ended at);
 * it is not an event history.
 */
public record FunnelReportResponse(int days, int total, int open, int confirmed, int declined, List<Step> funnel,
                                   Map<ProposalStage, Integer> byStage, List<FranchiseRow> byFranchise, Complaints complaints) {

    /** One step of the funnel: how many proposals reached it, and what share of all proposals that is. */
    public record Step(String code, int count, double percent) {
    }

    /** One franchise's proposals; the franchise id is shown because its name belongs to the franchise service. */
    public record FranchiseRow(String franchiseId, int total, int open, int confirmed, int declined) {
    }

    /** Complaints still needing action in the same scope. */
    public record Complaints(int open, int escalated) {
    }
}
