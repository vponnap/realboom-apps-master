package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SuccessStory {
    private String id;

    @NotBlank
    private String submitterProfileId;

    @NotBlank
    private String partnerProfileId;

    @NotBlank
    @Size(max = 200)
    private String title;

    @NotBlank
    @Size(max = 5000)
    private String story;

    @NotNull
    private DomainEnums.ReviewStatus status;

    /** The confirmed broker-led proposal this story comes from; null for a story a member submitted. */
    private String proposalId;

    /** Wedding photo or invitation in the document store; required for a story that comes from a proposal. */
    private String proofDocumentId;

    private String reviewerUserId;

    private Instant reviewedAt;

    @Size(max = 1000)
    private String reviewNotes;

    @NotNull
    private Instant createdAt;

    @NotNull
    private Instant updatedAt;
}
