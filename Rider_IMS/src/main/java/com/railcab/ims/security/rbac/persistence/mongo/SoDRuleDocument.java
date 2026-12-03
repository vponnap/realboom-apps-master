package com.railcab.ims.security.rbac.persistence.mongo;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.security.rbac.SoDRule}.
 * Mapped to/from the domain class by {@code SoDRuleMongoRepositoryAdapter}.
 */
@Document(collection = "sod_rules")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SoDRuleDocument {

    @Id
    private String id;

    private String roleCodeA;
    private String roleCodeB;
    private boolean hardBlock;
}
