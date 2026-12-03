package com.railcab.ims.receiving;

import java.math.BigDecimal;
import java.time.LocalDate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §5.3 one line of a {@link ReceiptDocument} — embedded value object, not its own aggregate (mirrors
 * how {@code MovementEndpoint} is embedded in {@code Movement}).
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class ReceiptLine {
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
