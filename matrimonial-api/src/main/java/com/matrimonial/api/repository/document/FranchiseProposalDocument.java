package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums;
import com.matrimonial.api.domain.franchise.ProposalStage;
import java.time.Instant;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/** Persistence form of {@link com.matrimonial.api.domain.franchise.FranchiseProposal} (collection franchise_proposals). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "franchise_proposals")
public class FranchiseProposalDocument {
    @Id
    private String id;

    @Indexed
    private String tenantId;

    @Indexed
    private String franchiseId;

    @Indexed
    private String franchiseBId;

    @Indexed
    private String profileAId;

    @Indexed
    private String profileBId;

    @Indexed
    private ProposalStage stage;

    private Instant meetingAt;

    private String meetingVenue;

    private LocalDate weddingDate;

    private String declineReason;

    private Instant confirmedAAt;

    private FranchiseMatrimonyEnums.ConsentMode confirmedAMode;

    private String confirmedAEvidence;

    private Instant confirmedBAt;

    private FranchiseMatrimonyEnums.ConsentMode confirmedBMode;

    private String confirmedBEvidence;

    @Indexed
    private FranchiseMatrimonyEnums.CommissionStatus commissionStatus;

    private String commissionError;

    private Instant commissionPostedAt;

    private Instant meetingReminderSentAt;

    private Instant firstResponseDueAt;

    private Instant slaBreachNotifiedAt;

    private String createdBy;

    private Instant createdAt;

    private Instant updatedAt;

    @Version
    private Long version;
}
