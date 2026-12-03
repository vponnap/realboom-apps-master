package com.rider.customerservice.rating.customerrating.adapter.out;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

/** Row of {@code customer_rating_by_driver} (Flyway V9): one driver rating of a customer per ride. */
@Entity
@Table(name = "customer_rating_by_driver",
        uniqueConstraints = @UniqueConstraint(name = "ux_customer_rating_by_driver_ride", columnNames = "ride_id"),
        indexes = @Index(name = "idx_customer_rating_by_driver_tenant_customer", columnList = "tenant_id, customer_id"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class CustomerRatingByDriverEntity {

    @Id
    private String id;

    @Column(name = "tenant_id")
    private String tenantId;

    @Column(name = "ride_id", nullable = false)
    private String rideId;

    @Column(name = "customer_id", nullable = false)
    private String customerId;

    @Column(name = "driver_id", nullable = false)
    private String driverId;

    @Column(nullable = false)
    private int rating;

    @Column(length = 500)
    private String comment;

    // Stored with its offset (TIMESTAMPTZ in V9): bound as an offset date-time so no driver shifts it by the JVM zone.
    @Column(name = "created_at", nullable = false)
    @JdbcTypeCode(SqlTypes.TIMESTAMP_WITH_TIMEZONE)
    private Instant createdAt;
}
