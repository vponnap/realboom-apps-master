package com.railcab.ims.outbound;

import java.math.BigDecimal;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** §5.5 one line of an {@link OutboundOrder} — embedded value object, not its own aggregate. */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class OutboundOrderLine {
    private String itemId;
    private BigDecimal quantity;

    /** The specific bucket hard-allocated to this line (FR-OUT-002/003). */
    private String allocatedLocationId;
    private String allocatedLot;
    private String allocatedSerial;

    private BigDecimal pickedQuantity;
    private boolean shortPicked;
    private BigDecimal packedQuantity;
    private boolean backordered;
    private String notes;
}
