package com.rider.admin.notification.dto;

import lombok.Data;

import java.time.Instant;
import java.util.List;

/** Incoming body from Rider_AdminWeb's broadcast-dialog.ts. */
@Data
public class BroadcastSendRequest {
    private String title;
    private String message;
    /** ALL | USERS | DRIVERS | VENDORS -- VENDORS is rejected, NMS has no such segment. */
    private String targetAudience;
    private String city;
    /** No NMS equivalent -- accepted but ignored. */
    private Integer lastActiveDays;
    /** PUSH | SMS | IN_APP (PUSH maps to NMS's FCM_PUSH). */
    private List<String> channels;
    private Instant scheduledAt;
}
