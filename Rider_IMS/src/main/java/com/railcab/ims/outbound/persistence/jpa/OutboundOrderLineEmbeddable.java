package com.railcab.ims.outbound.persistence.jpa;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-embeddable shape for {@link com.railcab.ims.outbound.OutboundOrderLine}, stored via
 * {@code @ElementCollection} on {@link OutboundOrderEntity#getLines()} (see the
 * {@code outbound_order_lines} table). Mapped to/from the domain type by
 * {@code OutboundOrderJpaRepositoryAdapter}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Embeddable
public class OutboundOrderLineEmbeddable {

    @Column(name = "item_id", length = 36)
    private String itemId;

    @Column(name = "quantity", precision = 18, scale = 6)
    private BigDecimal quantity;

    @Column(name = "allocated_location_id", length = 36)
    private String allocatedLocationId;

    @Column(name = "allocated_lot", length = 30)
    private String allocatedLot;

    @Column(name = "allocated_serial", length = 50)
    private String allocatedSerial;

    @Column(name = "picked_quantity", precision = 18, scale = 6)
    private BigDecimal pickedQuantity;

    @Column(name = "short_picked", nullable = false)
    private boolean shortPicked;

    @Column(name = "packed_quantity", precision = 18, scale = 6)
    private BigDecimal packedQuantity;

    @Column(name = "backordered", nullable = false)
    private boolean backordered;

    @Column(name = "notes", length = 500)
    private String notes;
}
