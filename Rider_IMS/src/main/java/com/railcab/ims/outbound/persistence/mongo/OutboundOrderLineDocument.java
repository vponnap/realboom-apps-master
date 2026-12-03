package com.railcab.ims.outbound.persistence.mongo;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Nested Mongo shape for one line of an outbound order — mirrors
 * {@link com.railcab.ims.outbound.OutboundOrderLine} field-for-field. Mongo preserves list order
 * natively, so no ordering annotation is needed (unlike the JPA {@code @OrderColumn} side).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutboundOrderLineDocument {
    private String itemId;
    private BigDecimal quantity;
    private String allocatedLocationId;
    private String allocatedLot;
    private String allocatedSerial;
    private BigDecimal pickedQuantity;
    private boolean shortPicked;
    private BigDecimal packedQuantity;
    private boolean backordered;
    private String notes;
}
