package com.railcab.reports.generation.storage.file.persistence.jpa;

import org.hibernate.annotations.UuidGenerator;

import com.railcab.reports.constants.EnumHelper.FileStatusEnum;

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
@Table(name = "file_upload_metadata")
public class FileUploadMetadataEntity {
    /** Organization (tenant) that owns this row; Hibernate fills it from the current TenantContext and filters on it. */
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = com.railcab.reports.tenant.TenantConstants.COLUMN_OWNER_TENANT_ID, length = 64, updatable = false)
    private String ownerTenantId;


    @Id
    @GeneratedValue
    @UuidGenerator
    private String id;

    private String productName;
    private String fileName;
    private String title;
    private String versionId;
    private String filePath;

    @Enumerated(EnumType.STRING)
    private FileStatusEnum fileStatus;

    private String fileUploadedDate;
    private String fileUploadedTime;
}
