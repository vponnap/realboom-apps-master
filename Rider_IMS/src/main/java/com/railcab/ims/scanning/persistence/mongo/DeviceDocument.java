package com.railcab.ims.scanning.persistence.mongo;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.enums.ImsEnums.DeviceType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.scanning.Device}.
 * Mapped to/from the domain class by {@code DeviceMongoRepositoryAdapter}.
 */
@Document(collection = "devices")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeviceDocument {

    @Id
    private String id;

    private DeviceType deviceType;
    private String assignedToUserId;
    private String firmwareVersion;
    private Integer batteryPercent;
    private Instant lastSeenAt;
    private boolean active;
    private String deactivationReason;
    private int version;
}
