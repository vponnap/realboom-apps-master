package com.railcab.ims.security.rbac.persistence.jpa;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.security.rbac.RoleAssignment}.
 * Mapped to/from the domain class by {@code RoleAssignmentJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "role_assignments")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoleAssignmentEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "user_id", nullable = false, length = 100)
    private String userId;

    @Column(name = "role_id", nullable = false, length = 36)
    private String roleId;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "role_assignment_scope_entities", joinColumns = @JoinColumn(name = "role_assignment_id"))
    @Column(name = "entity_id")
    @Builder.Default
    private Set<String> scopeEntityIds = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "role_assignment_scope_sites", joinColumns = @JoinColumn(name = "role_assignment_id"))
    @Column(name = "site_id")
    @Builder.Default
    private Set<String> scopeSiteIds = new HashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "role_assignment_scope_item_categories", joinColumns = @JoinColumn(name = "role_assignment_id"))
    @Column(name = "item_category_id")
    @Builder.Default
    private Set<String> scopeItemCategoryIds = new HashSet<>();

    @Column(name = "effective_from")
    private Instant effectiveFrom;

    @Column(name = "effective_until")
    private Instant effectiveUntil;

    @Column(name = "delegated_from_user_id", length = 100)
    private String delegatedFromUserId;

    @Column(nullable = false)
    private boolean active;

    @Column(nullable = false)
    private int version;

    @Embedded
    private AuditInfoEmbeddable audit;
}
