package com.railcab.ims.receiving.persistence.jpa;

import java.util.List;

import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.enums.ImsEnums.ReceiptSourceType;
import com.railcab.ims.enums.ImsEnums.ReceiptState;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.receiving.ReceiptDocument}.
 * Mapped to/from the domain class by {@code ReceiptJpaRepositoryAdapter}.
 *
 * <p>{@code lines} uses {@code @ElementCollection} + {@code @OrderColumn} (rather than the
 * flattened-prefixed-column approach used by {@code MovementEntity}'s single embedded endpoint)
 * because {@code ReceiptDocument} carries a *list* of {@link ReceiptLineEmbeddable} value objects.
 * The {@code @OrderColumn} is load-bearing: {@code ReceiptService} addresses lines by list index
 * (e.g. {@code releaseFromQuarantine(receiptId, lineIndex, ...)}), so insertion order must survive
 * round-trips reliably rather than relying on incidental row order.
 */
@Entity
@Table(name = "receipts")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReceiptEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 30)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 20)
    private ReceiptSourceType sourceType;

    @Column(name = "source_ref", length = 60)
    private String sourceRef;

    @Column(name = "legal_entity_id", nullable = false, length = 36)
    private String legalEntityId;

    @Column(name = "site_id", nullable = false, length = 36)
    private String siteId;

    @Column(name = "supplier_ref", length = 60)
    private String supplierRef;

    @Column(name = "blind_reason", length = 500)
    private String blindReason;

    @Column(name = "blind_approver", length = 100)
    private String blindApprover;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReceiptState state;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "receipt_lines", joinColumns = @JoinColumn(name = "receipt_id"))
    @OrderColumn(name = "line_index")
    private List<ReceiptLineEmbeddable> lines;

    @Column(name = "movement_set_id", length = 36)
    private String movementSetId;

    @Column(nullable = false)
    private int version;

    @Embedded
    private AuditInfoEmbeddable audit;
}
