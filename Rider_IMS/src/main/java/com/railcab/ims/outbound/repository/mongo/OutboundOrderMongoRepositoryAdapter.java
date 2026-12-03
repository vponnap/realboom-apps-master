package com.railcab.ims.outbound.repository.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.outbound.OutboundOrder;
import com.railcab.ims.outbound.OutboundOrderLine;
import com.railcab.ims.outbound.OutboundOrderRepository;
import com.railcab.ims.outbound.persistence.mongo.OutboundOrderDocument;
import com.railcab.ims.outbound.persistence.mongo.OutboundOrderLineDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class OutboundOrderMongoRepositoryAdapter implements OutboundOrderRepository {

    private final OutboundOrderMongoSpringRepository springRepository;

    OutboundOrderMongoRepositoryAdapter(OutboundOrderMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public OutboundOrder save(OutboundOrder order) {
        return toDomain(springRepository.save(toDocument(order)));
    }

    @Override
    public Optional<OutboundOrder> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    private OutboundOrder toDomain(OutboundOrderDocument doc) {
        return OutboundOrder.builder()
                .id(doc.getId())
                .channel(doc.getChannel())
                .sourceRef(doc.getSourceRef())
                .legalEntityId(doc.getLegalEntityId())
                .siteId(doc.getSiteId())
                .customerRef(doc.getCustomerRef())
                .priority(doc.getPriority())
                .promisedDate(doc.getPromisedDate())
                .state(doc.getState())
                .lines(toLines(doc.getLines()))
                .waveId(doc.getWaveId())
                .sscc(doc.getSscc())
                .despatchMovementSetId(doc.getDespatchMovementSetId())
                .version(doc.getVersion())
                .audit(toAuditInfo(doc.getAudit()))
                .build();
    }

    private OutboundOrderDocument toDocument(OutboundOrder order) {
        return OutboundOrderDocument.builder()
                .id(order.getId())
                .channel(order.getChannel())
                .sourceRef(order.getSourceRef())
                .legalEntityId(order.getLegalEntityId())
                .siteId(order.getSiteId())
                .customerRef(order.getCustomerRef())
                .priority(order.getPriority())
                .promisedDate(order.getPromisedDate())
                .state(order.getState())
                .lines(toLineDocuments(order.getLines()))
                .waveId(order.getWaveId())
                .sscc(order.getSscc())
                .despatchMovementSetId(order.getDespatchMovementSetId())
                .version(order.getVersion())
                .audit(toAuditInfoDocument(order.getAudit()))
                .build();
    }

    private List<OutboundOrderLine> toLines(List<OutboundOrderLineDocument> lines) {
        if (lines == null) {
            return null;
        }
        return lines.stream().map(this::toLine).toList();
    }

    private List<OutboundOrderLineDocument> toLineDocuments(List<OutboundOrderLine> lines) {
        if (lines == null) {
            return null;
        }
        return lines.stream().map(this::toLineDocument).toList();
    }

    private OutboundOrderLine toLine(OutboundOrderLineDocument line) {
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

    private OutboundOrderLineDocument toLineDocument(OutboundOrderLine line) {
        return OutboundOrderLineDocument.builder()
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

    private AuditInfo toAuditInfo(AuditInfoDocument audit) {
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

    private AuditInfoDocument toAuditInfoDocument(AuditInfo audit) {
        if (audit == null) {
            return null;
        }
        return AuditInfoDocument.builder()
                .createdBy(audit.getCreatedBy())
                .createdAt(audit.getCreatedAt())
                .updatedBy(audit.getUpdatedBy())
                .updatedAt(audit.getUpdatedAt())
                .build();
    }
}
