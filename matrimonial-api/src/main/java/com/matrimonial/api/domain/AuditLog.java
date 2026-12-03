package com.matrimonial.api.domain;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * A single unified activity feed across ops actions that otherwise each keep their own
 * review trail (ProfileReview, Report.resolutionNotes, SuccessStory review fields) - this
 * doesn't replace those, it's an additional cross-domain "who did what when" view over them.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditLog {
    private String id;

    @NotBlank
    private String actorUserId;

    @NotNull
    private DomainEnums.AuditAction action;

    @NotNull
    private DomainEnums.AuditEntityType entityType;

    @NotBlank
    private String entityId;

    private String details;

    @NotNull
    private Instant createdAt;
}
