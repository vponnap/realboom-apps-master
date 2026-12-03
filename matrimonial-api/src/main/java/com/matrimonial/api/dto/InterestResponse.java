package com.matrimonial.api.dto;

import com.matrimonial.api.domain.DomainEnums;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InterestResponse {
    private String id;
    private String senderProfileId;
    private String senderFullName;

    /** Main photo of each party, so a list can show a face instead of a placeholder.
     *  Both sides are sent because the caller shows whichever one is "the other person",
     *  and that flips between the Received and Sent tabs. */
    private String senderPrimaryPhotoId;
    private String receiverProfileId;
    private String receiverFullName;
    private String receiverPrimaryPhotoId;
    private DomainEnums.InterestStatus status;
    private Instant createdAt;
    private Instant updatedAt;

    /**
     * Whether the two can actually message each other right now. ACCEPTED alone is not
     * enough: either side may since have unmatched, which revokes messaging while leaving
     * the Interest row ACCEPTED forever (status records what happened, not what is still
     * true). Clients gate their chat affordance on this, not on the status - an interest
     * row offering a chat that the server then refuses is the bug this exists to prevent.
     */
    private boolean messagingAllowed;
}
