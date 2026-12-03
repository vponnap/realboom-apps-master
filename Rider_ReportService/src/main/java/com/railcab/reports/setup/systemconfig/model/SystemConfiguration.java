package com.railcab.reports.setup.systemconfig.model;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.constants.EnumHelper.EtlTriggerMode;
import com.railcab.reports.constants.EnumHelper.MailProvidersEnum;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.ReportScope;
import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.constants.EnumHelper.SaveAction;
import com.railcab.reports.constants.EnumHelper.StorageCategoryEnum;
import com.railcab.reports.constants.EnumHelper.XlsxOverflowMode;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.notification.model.MailConfig;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@Data
@EqualsAndHashCode(callSuper = false)
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Document(collection = ReportsConstants.C001SYSTEMCONFIGURATION)
// A product name is unique within an organization (it was unique platform-wide in the single-tenant original).
@org.springframework.data.mongodb.core.index.CompoundIndex(name = "ownerTenantId_productName", def = "{'ownerTenantId': 1, 'productName': 1}", unique = true, partialFilter = "{ 'isDeleted': false }")
@JsonIgnoreProperties(ignoreUnknown = true, allowGetters = true)
public class SystemConfiguration implements Serializable, com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


	private static final long serialVersionUID = 1L;

	@JsonPropertyDescription("Primary identifier of the product configuration document")
	@Id
	private String id;

	@JsonPropertyDescription("Unique name of the product or module")
	@NotEmpty(message = "Product name cannot be empty")
	private String productName;

	/**
	 * List of storage providers (S3, Azure, GCP, Mount, SFTP) used for this product
	 */
	@JsonPropertyDescription("List of storage providers enabled for this product")
	private List<StorageCategoryEnum> storageProvider;

	/**
	 * Database provider (e.g., MongoDB, PostgreSQL)
	 */
	@JsonPropertyDescription("Database provider used by the product")
	private DatabaseProvidersEnum databaseProvider;

	/**
	 * Mail provider (e.g., SMTP, AWS SES)
	 */
//	@JsonPropertyDescription("Mail service provider used for outbound communication")
//	private MailProvidersEnum mailProvider;

	/**
	 * Configuration for file storage; mandatory if storageProvider is selected
	 */
	@JsonPropertyDescription("File storage configuration details for selected storage providers")
	@Valid
	@NotEmpty(message = "fileStorageInfo cannot be empty when storage providers are selected")
	private List<FileStorageInfo> fileStorageInfo;

	/**
	 * Mail configuration (SMTP/other)
	 */
//	@JsonPropertyDescription("Mail configuration settings including host, port, and credentials")
//	@Valid
//	private MailConfig mailConfig;

	/**
	 * Database configuration including credentials and keys
	 */
	@JsonPropertyDescription("Database connection and credential configuration")
	@Valid
	private DatabaseConfig databaseConfig;

	/**
	 * Configuration for aesKey; mandatory if storageProvider is selected
	 */
	@JsonPropertyDescription("AES encryption key used for securing files and sensitive data")
	@Valid
	private String aesKey;

	@JsonPropertyDescription("Optional description providing additional context about the product configuration")
	@Valid
	private String description;

	@JsonPropertyDescription("Indicates whether collection field metadata has been successfully loaded into the system")
	private boolean collectionsFieldMetadataLoaded;

	@JsonPropertyDescription("Indicates whether the database connection was successfully verified using the configured credentials and network settings.")
	private boolean databaseConnectionVerified;

//	@JsonPropertyDescription("Indicates whether the SFTP connection was successfully verified, including authentication and remote directory access.")
//	private boolean sftpConnectionVerified;

	@JsonPropertyDescription("Indicates whether the cloud storage connection (e.g., S3, GCP, Azure) was successfully verified using the configured access details.")
	private boolean cloudConnectionVerified;

//	@JsonPropertyDescription("Indicates whether the SMTP server connection was successfully verified for sending emails using the configured host and credentials.")
//	private boolean smtpConnectionVerified;

//	@JsonPropertyDescription("Indicates whether the Mailgun service connection was successfully verified for outbound email delivery using the configured API credentials.")
//	private boolean mailgunConnectionVerified;

	@JsonPropertyDescription("Output format of the report (CSV, XLSX, PDF).")
	private List<ReportFormatEnum> reportFormat;

	@JsonPropertyDescription("Layout type of the report (SUMMARY, DETAIL, AGGREGATED).")
	private List<ReportTypeEnum> reportType;

	// ---- Governance ----

	@JsonPropertyDescription("Indicates whether this product configuration is active")
	private Boolean active;

	@JsonPropertyDescription("Tenant identifier associated with this product configuration")
	private String tenantId;

	@JsonPropertyDescription("Identifier of the user or system that created this configuration")
	private String createdBy;

	@JsonPropertyDescription("Timestamp when the configuration was created")
	@JsonIgnore
	private Instant createdAt;

	@JsonPropertyDescription("Primary business timezone for this product/tenant")
	@NotNull
	private String businessTimeZone;

	@JsonPropertyDescription("Marks the configuration as soft-deleted")
	private Boolean isDeleted = false;

	@JsonPropertyDescription("Timestamp when the configuration was deleted/deactivated")
	@JsonIgnore
	private Instant deletedAt;

	@JsonPropertyDescription("User or system who deleted/deactivated the configuration")
	private String deletedBy;

	@JsonPropertyDescription("Reason for deletion or deactivation")
	private String deleteReason;

	@JsonPropertyDescription("Version number of the system configuration. "
			+ "Used for optimistic locking and tracking configuration updates.")
	private Integer version;

	@JsonPropertyDescription("Action to be performed on the system configuration. "
			+ "AUTO_SAVE saves the configuration as a draft without decrypting sensitive fields. "
			+ "FINAL_SUBMIT performs final submission and triggers decryption of sensitive fields.")
	private SaveAction action;

	@JsonPropertyDescription("Indicates the last completed step index in the configuration flow. "
			+ "Used to restore the UI to the appropriate step when the configuration is reopened.")
	private Integer stepsCompleted;

	private Instant lastStepUpdatedAt;

	private Integer maxAllowedHeaderCountForPdf;
	private Long maxAllowedRowCountForPdf;

	private Integer maxAllowedHeaderCountForXLSX;
	private Long maxAllowedRowCountForXLSX;
	private Long xlsxRowsPerFileLimit;
	private Long xlsxRowsPerSheetLimit;

	@JsonFormat(with = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
	@JsonPropertyDescription("Allowed XLSX overflow handling modes. Defaults to MULTIPLE_FILES when not configured.")
	private List<XlsxOverflowMode> xlsxOverflowMode;
	
	@JsonPropertyDescription("Defines whether reports are merchant-level, product-level, or both")
	private ReportScope reportScope;

	@JsonPropertyDescription("Endpoint to fetch merchant details")
    private String merchantConfigEndpoint;

	@JsonPropertyDescription("Authentication token used to securely access the merchant details API. Typically a Bearer token (JWT/OAuth) included in the Authorization header for downstream service calls.")
    private String authToken;

	@JsonPropertyDescription("Feature flag to allow ETL tools to trigger report generation for this product.")
	private Boolean etlIntegrationEnabled = false;

	@JsonPropertyDescription("ETL trigger mode supported for this product. CALLBACK allows ETL completion callbacks; SCHEDULED keeps report execution on the regular scheduler.")
	private EtlTriggerMode etlTriggerMode;

	@JsonPropertyDescription("Optional shared token expected in the X-ETL-Token header for ETL callback requests.")
	private String etlCallbackToken;

	@JsonPropertyDescription("Identifier of the user or system that last modified this configuration")
	private String updatedBy;

	@JsonPropertyDescription("Timestamp when the configuration was last modified")
	@JsonIgnore
	private Instant updatedAt;

}
