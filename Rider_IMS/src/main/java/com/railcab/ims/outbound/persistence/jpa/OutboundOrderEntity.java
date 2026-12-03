package com.railcab.ims.outbound.persistence.jpa;

import java.time.LocalDate;
import java.util.List;

import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.enums.ImsEnums.DemandChannel;
import com.railcab.ims.enums.ImsEnums.OutboundOrderState;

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
 * JPA-specific persistence shape for {@link com.railcab.ims.outbound.OutboundOrder}.
 * Mapped to/from the domain class by {@code OutboundOrderJpaRepositoryAdapter}.
 *
 * <p>{@code lines} uses {@code @ElementCollection} + {@code @OrderColumn} (mirroring
 * {@code ReceiptEntity#getLines()}) because {@code OutboundOrder} carries a *list* of
 * {@link OutboundOrderLineEmbeddable} value objects. The {@code @OrderColumn} is load-bearing:
 * application code addresses lines by list index, so insertion order must survive round-trips
 * reliably rather than relying on incidental row order.
 */
@Entity
@Table(name = "outbound_orders")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutboundOrderEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DemandChannel channel;

    @Column(name = "source_ref", length = 60)
    private String sourceRef;

    @Column(name = "legal_entity_id", nullable = false, length = 36)
    private String legalEntityId;

    @Column(name = "site_id", nullable = false, length = 36)
    private String siteId;

    @Column(name = "customer_ref")
    private String customerRef;

    @Column(nullable = false)
    private int priority;

    @Column(name = "promised_date")
    private LocalDate promisedDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OutboundOrderState state;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "outbound_order_lines", joinColumns = @JoinColumn(name = "outbound_order_id"))
    @OrderColumn(name = "line_index")
    private List<OutboundOrderLineEmbeddable> lines;

    @Column(name = "wave_id")
    private String waveId;

    @Column(name = "sscc", length = 30)
    private String sscc;

    @Column(name = "despatch_movement_set_id", length = 36)
    private String despatchMovementSetId;

    @Column(nullable = false)
    private int version;

    @Embedded
    private AuditInfoEmbeddable audit;
}
