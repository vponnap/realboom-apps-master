package com.railcab.ims.security.rbac.persistence.mongo;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.security.rbac.PermissionCode;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.security.rbac.BreakGlassElevation}.
 * Mapped to/from the domain class by {@code BreakGlassElevationMongoRepositoryAdapter}.
 */
@Document(collection = "break_glass_elevations")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BreakGlassElevationDocument {

    @Id
    private String id;

    private String actorId;
    private PermissionCode permission;
    private String justification;
    private Instant grantedAt;
    private Instant expiresAt;
    private String reviewedBy;
    private Instant reviewedAt;
    private String reviewNotes;
}
