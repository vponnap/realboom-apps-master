package com.railcab.ims.scanning;

import java.time.Instant;

import com.railcab.ims.enums.ImsEnums.DeviceType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** §5.11 FR-SCN-008: device registration, assignment, firmware version, battery, last-seen. */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class Device {
    private String id;
    private DeviceType deviceType;
    private String assignedToUserId;
    private String firmwareVersion;
    private Integer batteryPercent;
    private Instant lastSeenAt;
    @Builder.Default
    private boolean active = true;
    private String deactivationReason;
    @Builder.Default
    private int version = 0;
}
