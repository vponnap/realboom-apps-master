package com.matrimonial.api.repository.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
@Document(collection = "rm_assignments")
public class RmAssignmentDocument {
    @Id
    private String id;

    @Indexed(unique = true)
    @NotBlank
    private String profileId;

    @Indexed
    @NotBlank
    private String opsUserId;

    @NotNull
    private Instant assignedAt;

    @NotNull
    private Instant updatedAt;
}
