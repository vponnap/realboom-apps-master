package com.railcab.ims.security.rbac.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.security.rbac.SoDRule}.
 * Mapped to/from the domain class by {@code SoDRuleJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "sod_rules")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SoDRuleEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "role_code_a", nullable = false, length = 40)
    private String roleCodeA;

    @Column(name = "role_code_b", nullable = false, length = 40)
    private String roleCodeB;

    @Column(name = "hard_block", nullable = false)
    private boolean hardBlock;
}
