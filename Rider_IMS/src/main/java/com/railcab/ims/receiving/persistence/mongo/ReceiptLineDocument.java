package com.railcab.ims.receiving.persistence.mongo;

import java.math.BigDecimal;
import java.time.LocalDate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Nested Mongo shape for one line of a receipt — mirrors
 * {@link com.railcab.ims.receiving.ReceiptLine} field-for-field. Mongo preserves list order
 * natively, so no ordering annotation is needed (unlike the JPA {@code @OrderColumn} side).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReceiptLineDocument {
    private String itemId;
    private BigDecimal expectedQuantity;
    private BigDecimal receivedQuantity;
    private String lot;
    private String serial;
    private LocalDate expiryDate;
    private BigDecimal unitCost;
    private String destLocationId;
    private boolean requiresInspection;
    private boolean overToleranceApproved;
    private String overToleranceApprover;
    private boolean damaged;
    private String notes;
}
