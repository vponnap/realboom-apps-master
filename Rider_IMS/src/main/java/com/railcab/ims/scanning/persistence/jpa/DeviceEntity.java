package com.railcab.ims.scanning.persistence.jpa;

import java.time.Instant;

import com.railcab.ims.enums.ImsEnums.DeviceType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.scanning.Device}.
 * Mapped to/from the domain class by {@code DeviceJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "devices")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeviceEntity {

    @Id
    @Column(length = 100)
    private String id;

    @Enumerated(EnumType.STRING)
    @Column(name = "device_type", nullable = false, length = 20)
    private DeviceType deviceType;

    @Column(name = "assigned_to_user_id", length = 100)
    private String assignedToUserId;

    @Column(name = "firmware_version", length = 40)
    private String firmwareVersion;

    @Column(name = "battery_percent")
    private Integer batteryPercent;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "deactivation_reason", length = 500)
    private String deactivationReason;

    @Column(nullable = false)
    private int version;
}
