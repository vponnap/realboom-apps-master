package com.railcab.reports.notification.persistence.jpa;

import java.time.Instant;

import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "notification")
public class NotificationEntity {
    /** Organization (tenant) that owns this row; Hibernate fills it from the current TenantContext and filters on it. */
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = com.railcab.reports.tenant.TenantConstants.COLUMN_OWNER_TENANT_ID, length = 64, updatable = false)
    private String ownerTenantId;


    @Id
    @GeneratedValue
    @UuidGenerator
    private String id;

    private String userId;
    private String title;

    @Column(columnDefinition = "TEXT")
    private String message;

    private String module;
    private String type;

    @Builder.Default
    private boolean read = false;

    private Instant createdAt;
}
