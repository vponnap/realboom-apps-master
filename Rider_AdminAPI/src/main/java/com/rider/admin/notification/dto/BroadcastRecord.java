package com.rider.admin.notification.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.Instant;
import java.util.List;

/** Wire shape expected by Rider_AdminWeb's BroadcastRecord (notifications.ts). */
@Data
public class BroadcastRecord {
    private String id;
    private String title;
    private String message;
    @JsonProperty("target_audience")
    private String targetAudience;
    @JsonProperty("target_city")
    private String targetCity;
    private List<String> channels;
    private String status;
    @JsonProperty("scheduled_at")
    private Instant scheduledAt;
    @JsonProperty("created_at")
    private Instant createdAt;
}
