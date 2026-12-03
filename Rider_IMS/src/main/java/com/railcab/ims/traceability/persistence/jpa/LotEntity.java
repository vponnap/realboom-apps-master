package com.railcab.ims.traceability.persistence.jpa;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.enums.ImsEnums.LotQualityStatus;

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
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.traceability.Lot}.
 * Mapped to/from the domain class by {@code LotJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "lots")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LotEntity {

    @Id
    @Column(length = 100)
    private String id;

    @Column(name = "item_id", nullable = false, length = 36)
    private String itemId;

    @Column(name = "lot_number", nullable = false, length = 30)
    private String lotNumber;

    @Column(name = "manufacture_date")
    private LocalDate manufactureDate;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "quality_status", nullable = false, length = 20)
    private LotQualityStatus qualityStatus;

    @Column(name = "supplier_lot", length = 40)
    private String supplierLot;

    @Column(name = "coa_document_ref")
    private String coaDocumentRef;

    /** FR-TRC-002: genealogy for repacked/reworked/blended lots. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "lot_parent_lots", joinColumns = @JoinColumn(name = "lot_id"))
    @Column(name = "parent_lot_id")
    @Builder.Default
    private Set<String> parentLotIds = new HashSet<>();

    @Column(name = "recall_id", length = 36)
    private String recallId;

    @Column(nullable = false)
    private int version;

    @Embedded
    private AuditInfoEmbeddable audit;
}
