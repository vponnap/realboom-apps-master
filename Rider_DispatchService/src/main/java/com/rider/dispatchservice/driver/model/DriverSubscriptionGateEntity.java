package com.rider.dispatchservice.driver.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * The last subscription answer Rider_FranchiseService gave for a driver ({@code driver_subscription_gate}, V14): reused for a short
 * while, and the fallback when Franchise cannot be reached.
 */
@Entity
@Table(name = "driver_subscription_gate")
@Getter
@Setter
@NoArgsConstructor
public class DriverSubscriptionGateEntity {

    @Id
    @Column(name = "driver_id", length = 64)
    private String driverId;

    @Column(name = "tenant_id", nullable = false, length = 64)
    private String tenantId;

    @Column(name = "required", nullable = false)
    private boolean required;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "valid_until")
    private Instant validUntil;

    @Column(name = "blocked_reason", length = 30)
    private String blockedReason;

    @Column(name = "checked_at", nullable = false)
    private Instant checkedAt;

    /** @return true when this answer let the driver work: no subscription needed, or theirs active */
    public boolean allowsWork() {
        return !required || active;
    }
}
