package com.railcab.reports.notification.model;


import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.reports.constants.ReportsConstants;

import java.time.Instant;

//@Document(collection = "notifications")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Document(collection = ReportsConstants.C016_NOTIFICATIONS)
@CompoundIndex(name = "user_created_idx", def = "{'userId': 1, 'createdAt': -1}")
public class Notification implements com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


    @Id
    private String id;

    @Indexed
    private String userId;
    private String title;
    private String message;
    private String module;
    private String type;
    private boolean read = false;
    //"30d"   → 30 days
    //"12h"   → 12 hours
    //"15m"   → 15 minutes
    //"60s"   → 60 seconds
    @Indexed(expireAfter = "30d")
    private Instant createdAt;
}

