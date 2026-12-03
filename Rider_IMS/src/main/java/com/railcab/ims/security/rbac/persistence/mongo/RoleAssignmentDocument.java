package com.railcab.ims.security.rbac.persistence.mongo;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.security.rbac.RoleAssignment}.
 * Mapped to/from the domain class by {@code RoleAssignmentMongoRepositoryAdapter}.
 */
@Document(collection = "role_assignments")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoleAssignmentDocument {

    @Id
    private String id;

    @Indexed
    private String userId;

    private String roleId;

    @Builder.Default
    private Set<String> scopeEntityIds = new HashSet<>();
    @Builder.Default
    private Set<String> scopeSiteIds = new HashSet<>();
    @Builder.Default
    private Set<String> scopeItemCategoryIds = new HashSet<>();

    private Instant effectiveFrom;
    private Instant effectiveUntil;
    private String delegatedFromUserId;

    private boolean active;
    private int version;

    private AuditInfoDocument audit;
}
