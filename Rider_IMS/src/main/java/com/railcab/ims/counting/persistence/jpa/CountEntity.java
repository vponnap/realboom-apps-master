package com.railcab.ims.counting.persistence.jpa;

import java.math.BigDecimal;

import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.enums.ImsEnums.CountState;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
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
 * JPA-specific persistence shape for {@link com.railcab.ims.counting.CountDocument}.
 * Mapped to/from the domain class by {@code CountJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "counts")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CountEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "legal_entity_id", nullable = false, length = 36)
    private String legalEntityId;

    @Column(name = "site_id", nullable = false, length = 36)
    private String siteId;

    @Column(name = "location_id", nullable = false, length = 36)
    private String locationId;

    @Column(name = "item_id", length = 36)
    private String itemId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CountState state;

    @Column(name = "assigned_to", length = 100)
    private String assignedTo;

    @Column(name = "counted_by", length = 100)
    private String countedBy;

    @Column(name = "counted_quantity", precision = 18, scale = 6)
    private BigDecimal countedQuantity;

    @Column(name = "expected_quantity_at_submit", precision = 18, scale = 6)
    private BigDecimal expectedQuantityAtSubmit;

    @Column(precision = 18, scale = 6)
    private BigDecimal variance;

    @Column(name = "root_cause_code", length = 30)
    private String rootCauseCode;

    @Column(name = "approved_by", length = 100)
    private String approvedBy;

    @Column(name = "movement_set_id", length = 36)
    private String movementSetId;

    @Column(nullable = false)
    private int version;

    @Embedded
    private AuditInfoEmbeddable audit;
}
