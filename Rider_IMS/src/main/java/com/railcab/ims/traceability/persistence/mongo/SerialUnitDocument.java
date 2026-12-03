package com.railcab.ims.traceability.persistence.mongo;

import java.time.LocalDate;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.enums.ImsEnums.SerialUnitState;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.traceability.SerialUnit}.
 * Mapped to/from the domain class by {@code SerialUnitMongoRepositoryAdapter}.
 */
@Document(collection = "serial_units")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SerialUnitDocument {

    @Id
    private String serialNumber;

    private String itemId;
    private String lotId;
    private SerialUnitState state;
    private String currentBucketKey;
    private LocalDate warrantyStart;
    private String customerRef;

    private int version;

    private AuditInfoDocument audit;
}
