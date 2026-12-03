package com.rider.admin.vehicle.model;

import lombok.Data;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import com.rider.admin.shared.persistence.DocumentTable;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Document(collection = "driver_vehicle_links")
@DocumentTable("driver_vehicle_links")
public class DriverVehicleLink {

    @Id
    private String id;

    private String driverId;
    private String vehicleId;
    private Instant startTime;
    private Instant endTime;
    private boolean active = true;

    @CreatedDate
    private Instant createdAt;
}
