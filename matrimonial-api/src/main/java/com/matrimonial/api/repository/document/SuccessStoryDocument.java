package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.DomainEnums;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "success_stories")
public class SuccessStoryDocument {
    @Id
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

    @Indexed
    @NotNull
    private DomainEnums.ReviewStatus status;
    private String proposalId;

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
