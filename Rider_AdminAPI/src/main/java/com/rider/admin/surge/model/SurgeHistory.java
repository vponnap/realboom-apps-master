package com.rider.admin.surge.model;

import lombok.Data;
import org.springframework.data.annotation.Id;
import com.rider.admin.shared.persistence.DocumentTable;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Document(collection = "surge_history")
@DocumentTable("surge_history")
public class SurgeHistory implements com.rider.admin.shared.persistence.TenantOwned {

    @Id
    private String id;

    /** Organization assigned by the verified caller; legacy null records belong to default. */
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String tenantId;

    private String zoneId;
    private int driversOnline;
    private int activeRideRequests;
    private double surgeMultiplier;
    private Instant recordedAt = Instant.now();
}
