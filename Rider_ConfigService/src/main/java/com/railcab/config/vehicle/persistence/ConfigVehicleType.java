package com.railcab.config.vehicle.persistence;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.railcab.config.vehicle.model.VehicleCategory;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/** Vehicle-type row (table {@code config_vehicle_type}); {@link #code} is upper case and unique per organization and among shared types. */
@Entity
@Table(name = "config_vehicle_type")
@Getter
@Setter
public class ConfigVehicleType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Organization that owns this row; null = shared by every organization. */
    @Column(name = "tenant_id", length = 64)
    private String tenantId;

    @Column(name = "code", nullable = false, length = 30)
    private String code;

    @Column(name = "name", nullable = false, length = 60)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 20)
    private VehicleCategory category;

    /** How many passengers the type seats; 1 to 20. */
    @Column(name = "passenger_capacity", nullable = false)
    private int passengerCapacity;

    @Column(name = "air_conditioned", nullable = false)
    private boolean airConditioned;

    /** Icon key the apps map to a drawable; not translated. */
    @Column(name = "icon", length = 40)
    private String icon;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "created_by", length = 64)
    private String createdBy;

    @Column(name = "updated_by", length = 64)
    private String updatedBy;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
