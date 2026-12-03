package com.railcab.ims.outbound.persistence.mongo;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.enums.ImsEnums.DemandChannel;
import com.railcab.ims.enums.ImsEnums.OutboundOrderState;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.outbound.OutboundOrder}.
 * Mapped to/from the domain class by {@code OutboundOrderMongoRepositoryAdapter}.
 */
@Document(collection = "outbound_orders")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutboundOrderDocument {

    @Id
    private String id;

    private DemandChannel channel;
    private String sourceRef;
    private String legalEntityId;
    private String siteId;
    private String customerRef;
    private int priority;
    private LocalDate promisedDate;
    private OutboundOrderState state;
    private List<OutboundOrderLineDocument> lines;
    private String waveId;
    private String sscc;
    private String despatchMovementSetId;
    private int version;

    private AuditInfoDocument audit;
}
