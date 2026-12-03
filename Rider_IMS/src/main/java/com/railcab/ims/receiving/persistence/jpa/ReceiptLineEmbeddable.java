package com.railcab.ims.receiving.persistence.jpa;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-embeddable shape for {@link com.railcab.ims.receiving.ReceiptLine}, stored via
 * {@code @ElementCollection} on {@link ReceiptEntity#getLines()} (see {@code receipt_lines} table).
 * Mapped to/from the domain type by {@code ReceiptJpaRepositoryAdapter}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Embeddable
public class ReceiptLineEmbeddable {

    @Column(name = "item_id", length = 36)
    private String itemId;

    @Column(name = "expected_quantity", precision = 18, scale = 6)
    private BigDecimal expectedQuantity;

    @Column(name = "received_quantity", precision = 18, scale = 6)
    private BigDecimal receivedQuantity;

    @Column(name = "lot", length = 30)
    private String lot;

    @Column(name = "serial", length = 50)
    private String serial;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Column(name = "unit_cost", precision = 18, scale = 4)
    private BigDecimal unitCost;

    @Column(name = "dest_location_id", length = 36)
    private String destLocationId;

    @Column(name = "requires_inspection", nullable = false)
    private boolean requiresInspection;

    @Column(name = "over_tolerance_approved", nullable = false)
    private boolean overToleranceApproved;

    @Column(name = "over_tolerance_approver", length = 100)
    private String overToleranceApprover;

    @Column(name = "damaged", nullable = false)
    private boolean damaged;

    @Column(name = "notes", length = 500)
    private String notes;
}
