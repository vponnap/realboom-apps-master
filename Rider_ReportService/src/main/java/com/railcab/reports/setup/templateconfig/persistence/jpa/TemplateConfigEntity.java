package com.railcab.reports.setup.templateconfig.persistence.jpa;

import org.hibernate.annotations.UuidGenerator;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
@Table(name = "template_config")
public class TemplateConfigEntity {
    /** Organization (tenant) that owns this row; Hibernate fills it from the current TenantContext and filters on it. */
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = com.railcab.reports.tenant.TenantConstants.COLUMN_OWNER_TENANT_ID, length = 64, updatable = false)
    private String ownerTenantId;


    @Id
    @GeneratedValue
    @UuidGenerator
    private String id;

    @Column(length = 100)
    private String productName;

    @Column(length = 200)
    private String templateName;

    @Enumerated(EnumType.STRING)
    private ReportFormatEnum reportFormat;

    @Column(length = 100)
    private String templateCode;

    @Builder.Default
    private Boolean isDeleted = false;

    private Boolean active;

    /**
     * STYLE or HTML (column {@code template_kind}, added by V2; every row stored before it reads STYLE through the
     * column default). Kept as a column, not only inside {@code payload}, so the per-product default-template lookups can
     * leave HTML templates out in the query itself.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "template_kind", length = 16, nullable = false)
    @Builder.Default
    private com.railcab.reports.setup.templateconfig.model.TemplateKind templateKind =
            com.railcab.reports.setup.templateconfig.model.TemplateKind.STYLE;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    private TemplateConfig payload;
}
