package com.matrimonial.api.domain.franchise;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A broker-led proposal between two customers of a franchise. Every change of stage has an append-only
 * {@link FranchiseProposalEvent}; this record only holds where the proposal stands now.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FranchiseProposal {
    private String id;
    private String tenantId;
    /** A's franchise; null when A is served by the organization itself. */
    private String franchiseId;
    /** B's franchise when it differs from A's (B's agent mediates their side); null when the same, or served by the organization. */
    private String franchiseBId;
    /** The customer who is shown the other's biodata first. */
    private String profileAId;
    private String profileBId;
    private ProposalStage stage;
    private Instant meetingAt;
    private String meetingVenue;
    private LocalDate weddingDate;
    private String declineReason;
    /** The two families' confirmation of the fixed marriage; the proposal is CONFIRMED when both are set. */
    private Instant confirmedAAt;
    private FranchiseMatrimonyEnums.ConsentMode confirmedAMode;
    private String confirmedAEvidence;
    private Instant confirmedBAt;
    private FranchiseMatrimonyEnums.ConsentMode confirmedBMode;
    private String confirmedBEvidence;
    /** Null until the marriage is confirmed. */
    private FranchiseMatrimonyEnums.CommissionStatus commissionStatus;
    private String commissionError;
    private Instant commissionPostedAt;
    /** When the reminder for the current meeting was sent to the agents; cleared when the meeting is set again. */
    private Instant meetingReminderSentAt;
    /** When the agents should have first acted on a customer's request (REQUESTED); null for proposals an agent created. */
    private Instant firstResponseDueAt;
    /** When the agents were told the first response is overdue; null until then. */
    private Instant slaBreachNotifiedAt;
    private String createdBy;
    private Instant createdAt;
    private Instant updatedAt;
    private Long version;

    /** True when the given side has confirmed. */
    public boolean confirmed(FranchiseMatrimonyEnums.Side side) {
        return (side == FranchiseMatrimonyEnums.Side.A ? confirmedAAt : confirmedBAt) != null;
    }

    /** True when the franchise is one of the two sides' franchises. */
    public boolean involvesFranchise(String franchise) {
        return franchise != null && (franchise.equals(franchiseId) || franchise.equals(franchiseBId));
    }

    /** True when the profile is one of the two sides. */
    public boolean involves(String profileId) {
        return profileId != null && (profileId.equals(profileAId) || profileId.equals(profileBId));
    }
}
