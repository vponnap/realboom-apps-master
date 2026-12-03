package com.railcab.ims.security.rbac.persistence.jpa;

import java.time.Instant;

import com.railcab.ims.security.rbac.PermissionCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.security.rbac.BreakGlassElevation}.
 * Mapped to/from the domain class by {@code BreakGlassElevationJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "break_glass_elevations")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BreakGlassElevationEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "actor_id", nullable = false, length = 100)
    private String actorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PermissionCode permission;

    @Column(nullable = false, length = 500)
    private String justification;

    @Column(name = "granted_at", nullable = false)
    private Instant grantedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "reviewed_by", length = 100)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "review_notes", length = 500)
    private String reviewNotes;
}
