package com.rider.customerservice.admin.dto;

import com.rider.customerservice.customer.entity.AccountStatus;
import com.rider.customerservice.customer.entity.CustomerEntity;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Admin-panel view of a customer, returned by /api/v1/internal/admin/customers/**. Timestamps are
 * ISO-8601 instants: the {@code customers} columns are zone-less TIMESTAMPs written with
 * {@code LocalDateTime.now()}, so they are interpreted in this service's JVM default zone.
 * A NULL status column (legacy rows) is reported as ACTIVE, matching the entity default.
 */
public record AdminCustomerResponse(
        String id,
        String name,
        String phoneNumber,
        String email,
        String city,
        String status,
        Instant suspendedUntil,
        String suspensionReason,
        String suspendedBy,
        Instant createdAt,
        Instant updatedAt
) {
    public static AdminCustomerResponse from(CustomerEntity c, ZoneId zone) {
        return new AdminCustomerResponse(
                c.getId(),
                c.getName(),
                c.getPhoneNumber(),
                c.getEmail(),
                c.getCity(),
                (c.getStatus() == null ? AccountStatus.ACTIVE : c.getStatus()).name(),
                toInstant(c.getSuspendedUntil(), zone),
                c.getSuspensionReason(),
                c.getSuspendedBy(),
                toInstant(c.getCreatedAt(), zone),
                toInstant(c.getUpdatedAt(), zone));
    }

    private static Instant toInstant(LocalDateTime value, ZoneId zone) {
        return value == null ? null : value.atZone(zone).toInstant();
    }
}
