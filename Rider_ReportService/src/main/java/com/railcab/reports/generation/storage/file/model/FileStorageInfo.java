package com.railcab.reports.generation.storage.file.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.EnumHelper.CloudVendorEnum;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * FileStorageInfo represents configuration details for different types of file storage providers.
 * 
 * Annotations:
 * - @Data: Lombok annotation to generate getters, setters, toString, equals, and hashCode.
 * - @NoArgsConstructor: Lombok annotation to generate a no-argument constructor.
 * - @AllArgsConstructor: Lombok annotation to generate a constructor with all fields.
 * - @JsonInclude(JsonInclude.Include.NON_NULL): Jackson annotation to exclude null fields when serializing to JSON.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FileStorageInfo {

    @JsonPropertyDescription("Storage provider category (e.g., S3, AzureBlob, GCS, Mount, SFTP)")
    private StorageCategoryEnum provider;

    @JsonPropertyDescription("Cloud vendor provider (e.g., AWS, Azure, GCP)")
    private CloudVendorEnum cloudVendorProvider;

    // ---------------- S3 (AWS) ----------------
    @JsonPropertyDescription("AWS region for S3 storage (e.g., 'us-east-1')")
    private String region;

    @JsonPropertyDescription("AWS access key ID")
    private String accessKeyId;

    @JsonPropertyDescription("AWS secret access key")
    private String secretKey;

    @JsonPropertyDescription("S3 bucket name")
    private String bucketName;

    @JsonPropertyDescription("Optional folder/path inside the S3 bucket")
    private String bucketPath;

    // ---------------- Azure Blob Storage ----------------
    @JsonPropertyDescription("Azure storage account name")
    private String azureAccountName;

    @JsonPropertyDescription("Azure storage account key")
    private String azureAccountKey;

    @JsonPropertyDescription("Azure blob container name")
    private String azureContainer;

    // ---------------- Google Cloud Storage (GCS) ----------------
    @JsonPropertyDescription("GCP project ID associated with the storage bucket")
    private String gcpProjectId;

    @JsonPropertyDescription("GCP service account JSON key file content or file path")
    private String gcpServiceAccountJson;

    @JsonPropertyDescription("GCS bucket name")
    private String gcsBucket;

    // ---------------- Mount (local/NFS) ----------------
    @JsonPropertyDescription("Local or NFS mount path for file storage")
    private String mountPath;

    // ---------------- SFTP ----------------
    @JsonPropertyDescription("SFTP server hostname or IP address")
    private String sftpHost;

    @JsonPropertyDescription("Port number of the SFTP server (default usually 22)")
    private int sftpPort;

    @JsonPropertyDescription("Username for SFTP authentication")
    private String sftpUser;

    @JsonPropertyDescription("Password for SFTP authentication")
    private String sftpPassword;

    @JsonPropertyDescription("Remote directory path on the SFTP server")
    private String remoteDir;
}
