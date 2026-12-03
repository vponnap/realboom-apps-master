package com.railcab.ims.common;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Embedded who/when stamp carried by every aggregate — the "actor" half of FR-SEC-006. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditInfo {
    private String createdBy;
    private Instant createdAt;
    private String updatedBy;
    private Instant updatedAt;

    public static AuditInfo createdBy(String actorId, Instant now) {
        return AuditInfo.builder().createdBy(actorId).createdAt(now).updatedBy(actorId).updatedAt(now).build();
    }

    public AuditInfo touchedBy(String actorId, Instant now) {
        return AuditInfo.builder()
                .createdBy(this.createdBy)
                .createdAt(this.createdAt)
                .updatedBy(actorId)
                .updatedAt(now)
                .build();
    }
}
