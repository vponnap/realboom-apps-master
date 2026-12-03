package com.railcab.ims.outbound.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.outbound.OutboundOrder;
import com.railcab.ims.outbound.OutboundOrderLine;
import com.railcab.ims.outbound.OutboundOrderRepository;
import com.railcab.ims.outbound.persistence.jpa.OutboundOrderEntity;
import com.railcab.ims.outbound.persistence.jpa.OutboundOrderLineEmbeddable;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class OutboundOrderJpaRepositoryAdapter implements OutboundOrderRepository {

    private final OutboundOrderJpaSpringRepository springRepository;

    OutboundOrderJpaRepositoryAdapter(OutboundOrderJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public OutboundOrder save(OutboundOrder order) {
        return toDomain(springRepository.save(toEntity(order)));
    }

    @Override
    public Optional<OutboundOrder> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private OutboundOrder toDomain(OutboundOrderEntity entity) {
        return OutboundOrder.builder()
                .id(entity.getId())
                .channel(entity.getChannel())
                .sourceRef(entity.getSourceRef())
                .legalEntityId(entity.getLegalEntityId())
                .siteId(entity.getSiteId())
                .customerRef(entity.getCustomerRef())
                .priority(entity.getPriority())
                .promisedDate(entity.getPromisedDate())
                .state(entity.getState())
                .lines(toLines(entity.getLines()))
                .waveId(entity.getWaveId())
                .sscc(entity.getSscc())
                .despatchMovementSetId(entity.getDespatchMovementSetId())
                .version(entity.getVersion())
                .audit(toAuditInfo(entity.getAudit()))
                .build();
    }

    private OutboundOrderEntity toEntity(OutboundOrder order) {
        return OutboundOrderEntity.builder()
                .id(order.getId())
                .channel(order.getChannel())
                .sourceRef(order.getSourceRef())
                .legalEntityId(order.getLegalEntityId())
                .siteId(order.getSiteId())
                .customerRef(order.getCustomerRef())
                .priority(order.getPriority())
                .promisedDate(order.getPromisedDate())
                .state(order.getState())
                .lines(toLineEmbeddables(order.getLines()))
                .waveId(order.getWaveId())
                .sscc(order.getSscc())
                .despatchMovementSetId(order.getDespatchMovementSetId())
                .version(order.getVersion())
                .audit(toAuditInfoEmbeddable(order.getAudit()))
                .build();
    }

    private List<OutboundOrderLine> toLines(List<OutboundOrderLineEmbeddable> lines) {
        if (lines == null) {
            return null;
        }
        return lines.stream().map(this::toLine).toList();
    }

    private List<OutboundOrderLineEmbeddable> toLineEmbeddables(List<OutboundOrderLine> lines) {
        if (lines == null) {
            return null;
        }
        return lines.stream().map(this::toLineEmbeddable).toList();
    }

    private OutboundOrderLine toLine(OutboundOrderLineEmbeddable line) {
        return OutboundOrderLine.builder()
                .itemId(line.getItemId())
                .quantity(line.getQuantity())
                .allocatedLocationId(line.getAllocatedLocationId())
                .allocatedLot(line.getAllocatedLot())
                .allocatedSerial(line.getAllocatedSerial())
                .pickedQuantity(line.getPickedQuantity())
                .shortPicked(line.isShortPicked())
                .packedQuantity(line.getPackedQuantity())
                .backordered(line.isBackordered())
                .notes(line.getNotes())
                .build();
    }

    private OutboundOrderLineEmbeddable toLineEmbeddable(OutboundOrderLine line) {
        return OutboundOrderLineEmbeddable.builder()
                .itemId(line.getItemId())
                .quantity(line.getQuantity())
                .allocatedLocationId(line.getAllocatedLocationId())
                .allocatedLot(line.getAllocatedLot())
                .allocatedSerial(line.getAllocatedSerial())
                .pickedQuantity(line.getPickedQuantity())
                .shortPicked(line.isShortPicked())
                .packedQuantity(line.getPackedQuantity())
                .backordered(line.isBackordered())
                .notes(line.getNotes())
                .build();
    }

    private AuditInfo toAuditInfo(AuditInfoEmbeddable audit) {
        if (audit == null) {
            return null;
        }
        return AuditInfo.builder()
                .createdBy(audit.getCreatedBy())
                .createdAt(audit.getCreatedAt())
                .updatedBy(audit.getUpdatedBy())
                .updatedAt(audit.getUpdatedAt())
                .build();
    }

    private AuditInfoEmbeddable toAuditInfoEmbeddable(AuditInfo audit) {
        if (audit == null) {
            return null;
        }
        return AuditInfoEmbeddable.builder()
                .createdBy(audit.getCreatedBy())
                .createdAt(audit.getCreatedAt())
                .updatedBy(audit.getUpdatedBy())
                .updatedAt(audit.getUpdatedAt())
                .build();
    }
}
