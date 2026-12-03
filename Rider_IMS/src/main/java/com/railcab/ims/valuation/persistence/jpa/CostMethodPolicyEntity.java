package com.railcab.ims.valuation.persistence.jpa;

import java.util.HashMap;
import java.util.Map;

import com.railcab.ims.enums.ImsEnums.CostMethod;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.valuation.CostMethodPolicy}.
 * Mapped to/from the domain class by {@code CostMethodPolicyJpaRepositoryAdapter}. No
 * {@code AuditInfo} field — {@code CostMethodPolicy} doesn't carry one.
 */
@Entity
@Table(name = "cost_method_policies")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CostMethodPolicyEntity {

    @Id
    @Column(name = "legal_entity_id", length = 36)
    private String legalEntityId;

    @Enumerated(EnumType.STRING)
    @Column(name = "default_method", nullable = false, length = 30)
    private CostMethod defaultMethod;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "cost_method_policy_overrides", joinColumns = @JoinColumn(name = "legal_entity_id"))
    @MapKeyColumn(name = "item_id")
    @Enumerated(EnumType.STRING)
    @Column(name = "cost_method")
    @Builder.Default
    private Map<String, CostMethod> itemOverrides = new HashMap<>();

    @Column(nullable = false)
    private int version;
}
