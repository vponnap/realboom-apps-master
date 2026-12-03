package com.railcab.ims.scanning.persistence.mongo;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.scanning.ScanEvent}.
 * Mapped to/from the domain class by {@code ScanEventMongoRepositoryAdapter}.
 */
@Document(collection = "scan_events")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScanEventDocument {

    @Id
    private String id;

    private String deviceId;
    private String rawData;
    private Instant clientCapturedAt;
    private Instant receivedAt;
}
