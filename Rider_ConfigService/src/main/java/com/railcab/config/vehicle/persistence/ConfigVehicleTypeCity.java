package com.railcab.config.vehicle.persistence;

import java.time.Instant;

import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** A city's switch for one vehicle type (table {@code config_vehicle_type_city}); no row means the type's own active flag applies. */
@Entity
@Table(name = "config_vehicle_type_city")
@Getter
@Setter
public class ConfigVehicleTypeCity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Organization that owns this switch; null = shared. */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    @Column(name = "vehicle_type_code", nullable = false, length = 30)
    private String vehicleTypeCode;

    @Column(name = "city_code", nullable = false, length = 20)
    private String cityCode;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
