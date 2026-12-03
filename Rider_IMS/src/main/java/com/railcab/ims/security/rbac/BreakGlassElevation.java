package com.railcab.ims.security.rbac;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** §5.14 FR-SEC-008: "Time-boxed break-glass elevation with mandatory justification and alerting." */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class BreakGlassElevation {
    private String id;
    private String actorId;
    private PermissionCode permission;
    private String justification;
    private Instant grantedAt;
    private Instant expiresAt;
    private String reviewedBy;
    private Instant reviewedAt;
    private String reviewNotes;

    public boolean isActive(Instant asOf) {
        return !asOf.isAfter(expiresAt);
    }
}
