package com.matrimonial.api.service.quality;

import com.matrimonial.api.domain.Complaint;
import com.matrimonial.api.domain.ComplaintStatus;
import com.matrimonial.api.domain.franchise.FranchiseProposal;
import com.matrimonial.api.domain.franchise.ProposalStage;
import com.matrimonial.api.dto.engagement.FunnelReportResponse;
import com.matrimonial.api.repository.ComplaintRepository;
import com.matrimonial.api.repository.FranchiseProposalRepository;
import com.matrimonial.api.service.franchise.FranchiseCustomerAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How broker-led proposals progress, for the franchises the caller may reach, or the whole organization for HQ. Bounded: it reads at most
 * {@link #MAX_PROPOSALS} proposals of the period, newest first, so a very busy period is a sample of the newest.
 */
@Service
@RequiredArgsConstructor
public class FunnelReportService {

    static final int MAX_PROPOSALS = 5000;
    static final int MAX_FRANCHISE_ROWS = 20;
    static final int MIN_DAYS = 1;
    static final int MAX_DAYS = 365;

    /** The funnel's steps, in order, with the lowest rank a proposal must have reached to count. */
    private static final Map<String, Integer> STEPS = new LinkedHashMap<>();

    static {
        STEPS.put("REQUESTED", 0);
        STEPS.put("SHOWN_TO_FIRST", 1);
        STEPS.put("FIRST_LIKED", 2);
        STEPS.put("SHOWN_TO_SECOND", 3);
        STEPS.put("SECOND_LIKED", 4);
        STEPS.put("MET", 6);
        STEPS.put("FAMILIES_AGREED", 8);
        STEPS.put("MARRIAGE_FIXED", 9);
        STEPS.put("CONFIRMED", 10);
    }

    private final FranchiseProposalRepository proposals;
    private final ComplaintRepository complaints;
    private final FranchiseCustomerAccess access;
    private final Clock clock;

    public FunnelReportResponse funnel(String tenantId, int days) {
        int period = Math.min(Math.max(days, MIN_DAYS), MAX_DAYS);
        List<String> franchises = access.callerFranchises();
        List<FranchiseProposal> found = tenantId == null ? List.of()
                : proposals.findCreatedSince(tenantId, franchises, clock.instant().minus(Duration.ofDays(period)), MAX_PROPOSALS);

        Map<ProposalStage, Integer> byStage = new EnumMap<>(ProposalStage.class);
        Map<String, int[]> perFranchise = new LinkedHashMap<>();
        int open = 0;
        int confirmed = 0;
        int declined = 0;
        int[] reached = new int[STEPS.size()];
        List<Integer> thresholds = new ArrayList<>(STEPS.values());
        for (FranchiseProposal proposal : found) {
            ProposalStage stage = proposal.getStage();
            byStage.merge(stage, 1, Integer::sum);
            int rank = rankOf(stage);
            for (int i = 0; i < thresholds.size(); i++) {
                if (rank >= thresholds.get(i)) {
                    reached[i]++;
                }
            }
            boolean isOpen = !stage.isTerminal();
            boolean isConfirmed = stage == ProposalStage.CONFIRMED;
            boolean isDeclined = stage.isDecline();
            if (isOpen) {
                open++;
            }
            if (isConfirmed) {
                confirmed++;
            }
            if (isDeclined) {
                declined++;
            }
            String franchise = proposal.getFranchiseId() != null ? proposal.getFranchiseId() : proposal.getFranchiseBId();
            if (franchise != null && (franchises.isEmpty() || franchises.contains(franchise))) {
                int[] row = perFranchise.computeIfAbsent(franchise, k -> new int[4]);
                row[0]++;
                row[1] += isOpen ? 1 : 0;
                row[2] += isConfirmed ? 1 : 0;
                row[3] += isDeclined ? 1 : 0;
            }
        }
        int total = found.size();
        List<FunnelReportResponse.Step> funnel = new ArrayList<>();
        int index = 0;
        for (String code : STEPS.keySet()) {
            int count = reached[index++];
            funnel.add(new FunnelReportResponse.Step(code, count, total == 0 ? 0 : Math.round(count * 1000.0 / total) / 10.0));
        }
        List<FunnelReportResponse.FranchiseRow> rows = perFranchise.entrySet().stream()
                .map(e -> new FunnelReportResponse.FranchiseRow(e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2], e.getValue()[3]))
                .sorted(Comparator.comparingInt(FunnelReportResponse.FranchiseRow::confirmed).reversed()
                        .thenComparing(Comparator.comparingInt(FunnelReportResponse.FranchiseRow::total).reversed()))
                .limit(MAX_FRANCHISE_ROWS).toList();
        return new FunnelReportResponse(period, total, open, confirmed, declined, funnel, byStage, rows, complaintsIn(tenantId, franchises));
    }

    private FunnelReportResponse.Complaints complaintsIn(String tenantId, List<String> franchises) {
        if (tenantId == null) {
            return new FunnelReportResponse.Complaints(0, 0);
        }
        List<Complaint> pending = complaints.findForStaff(tenantId, franchises, ComplaintStatus.RESOLVED, MAX_PROPOSALS);
        int open = (int) pending.stream().filter(c -> c.getStatus() == ComplaintStatus.OPEN).count();
        int escalated = (int) pending.stream().filter(c -> c.getStatus() == ComplaintStatus.ESCALATED).count();
        return new FunnelReportResponse.Complaints(open, escalated);
    }

    /** How far a proposal got: its stage's place in the path, and for an ended one the point it ended at. */
    static int rankOf(ProposalStage stage) {
        return switch (stage) {
            case REQUESTED -> 0;
            case SHARED -> 1;
            case A_LIKED -> 2;
            case SHOWN_TO_B -> 3;
            case B_LIKED -> 4;
            case MEETING_SET -> 5;
            case MET -> 6;
            case FAMILY_TALKS -> 7;
            case FAMILIES_AGREED -> 8;
            case MARRIAGE_FIXED -> 9;
            case CONFIRMED -> 10;
            case A_DECLINED -> 1;
            case B_DECLINED -> 3;
            case FAMILIES_DECLINED -> 6;
            case WITHDRAWN -> 0;
        };
    }
}
