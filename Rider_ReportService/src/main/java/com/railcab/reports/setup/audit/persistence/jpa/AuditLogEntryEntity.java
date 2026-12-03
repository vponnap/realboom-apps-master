package com.railcab.reports.setup.audit.persistence.jpa;

import org.hibernate.annotations.UuidGenerator;

import com.railcab.reports.setup.audit.model.AuditLogEntry;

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
@Table(name = "audit_log_entry")
public class AuditLogEntryEntity {
    /** Organization (tenant) that owns this row; Hibernate fills it from the current TenantContext and filters on it. */
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = com.railcab.reports.tenant.TenantConstants.COLUMN_OWNER_TENANT_ID, length = 64, updatable = false)
    private String ownerTenantId;


    @Id
    @GeneratedValue
    @UuidGenerator
    private String id;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    private AuditLogEntry payload;
}
