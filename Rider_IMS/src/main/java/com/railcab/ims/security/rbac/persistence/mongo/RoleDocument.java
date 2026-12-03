package com.railcab.ims.security.rbac.persistence.mongo;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.security.rbac.PermissionCode;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.security.rbac.Role}.
 * Mapped to/from the domain class by {@code RoleMongoRepositoryAdapter}.
 */
@Document(collection = "roles")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RoleDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    private String code;

    private String name;

    @Builder.Default
    private Set<PermissionCode> permissions = new HashSet<>();

    @Builder.Default
    private Map<PermissionCode, BigDecimal> thresholds = new HashMap<>();

    private boolean systemRole;
    private int version;

    private AuditInfoDocument audit;
}
