package com.railcab.ims.returns.persistence.jpa;

import java.math.BigDecimal;

import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.enums.ImsEnums.ReturnDisposition;
import com.railcab.ims.enums.ImsEnums.ReturnGrade;
import com.railcab.ims.enums.ImsEnums.ReturnState;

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
 * JPA-specific persistence shape for {@link com.railcab.ims.returns.ReturnOrder}.
 * Mapped to/from the domain class by {@code ReturnOrderJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "return_orders")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReturnOrderEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "original_movement_set_id", length = 36)
    private String originalMovementSetId;

    @Column(name = "legal_entity_id", nullable = false, length = 36)
    private String legalEntityId;

    @Column(name = "site_id", nullable = false, length = 36)
    private String siteId;

    @Column(name = "item_id", nullable = false, length = 36)
    private String itemId;

    @Column(nullable = false, precision = 18, scale = 6)
    private BigDecimal quantity;

    @Column(length = 30)
    private String lot;

    @Column(length = 50)
    private String serial;

    @Column(name = "customer_ref")
    private String customerRef;

    @Column(name = "reason_code", length = 30)
    private String reasonCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReturnState state;

    @Column(name = "authorised_by", length = 100)
    private String authorisedBy;

    @Column(name = "received_quantity", precision = 18, scale = 6)
    private BigDecimal receivedQuantity;

    @Column(name = "holding_location_id", length = 36)
    private String holdingLocationId;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ReturnGrade grade;

    @Column(name = "graded_by", length = 100)
    private String gradedBy;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ReturnDisposition disposition;

    @Column(name = "dispositioned_by", length = 100)
    private String dispositionedBy;

    @Column(name = "disposition_reason", length = 500)
    private String dispositionReason;

    @Column(name = "disposition_movement_set_id", length = 36)
    private String dispositionMovementSetId;

    @Column(name = "credit_triggered", nullable = false)
    private boolean creditTriggered;

    @Column(nullable = false)
    private int version;

    @Embedded
    private AuditInfoEmbeddable audit;
}
