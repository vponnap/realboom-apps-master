package com.railcab.reports.setup.merchant.model;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.ReportsConstants;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.CompoundIndexes;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.Data;
import lombok.NoArgsConstructor;

@Document(collection = ReportsConstants.C012_MERCHANT_DETAILS)
@CompoundIndexes({
        @CompoundIndex(name = "idx_merchant_directory_product_mid", def = "{'ownerTenantId': 1, 'productName': 1, 'mid': 1}", unique = true),
        @CompoundIndex(name = "idx_merchant_directory_product_status_mid", def = "{'productName': 1, 'status': 1, 'mid': 1}")
})
@Data
@NoArgsConstructor
public class MerchantDirectoryEntry implements com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


    @Id
    @JsonIgnore
    private String id;

    private String productName;

    @JsonProperty("merchantId")
    @JsonAlias({"id", "merchantID"})
    private String merchantId;

    @JsonProperty("mid")
    @JsonAlias({"merchantNumber", "merchantNo", "merchantCode"})
    private String mid;

    @JsonProperty("merchantName")
    private String merchantName;

    @JsonProperty("subMerchantId")
    private String subMerchantId;

    @JsonProperty("merchantVpa")
    private String merchantVpa;

    @JsonProperty("mccCode")
    private String mccCode;

    @JsonProperty("merchantStatus")
    private String merchantStatus;

    @JsonProperty("orchestrationEnabled")
    private Boolean orchestrationEnabled;

    @JsonProperty("tenantId")
    private String tenantId;

    private String email;

    private String mobileNumber;

    private String organizationId;
    
    private String status;

    @JsonPropertyDescription("Indicates whether this Merchant is active")
    private Boolean active;

    @JsonPropertyDescription("Identifier of the user or system that created this configuration")
    private String createdBy;

    @JsonPropertyDescription("Timestamp when the Merchant was created")
    @JsonIgnore
    private Instant createdAt;

//	@JsonPropertyDescription("Version number used for optimistic locking or configuration evolution")
//	private Integer version;

    @JsonPropertyDescription("Marks the configuration as soft deleted")
    private Boolean isDeleted = false;

    @JsonPropertyDescription("Version of this configuration")
    private Integer version;

    @JsonPropertyDescription("Indicates whether this version is the latest")
    private Boolean isLatest = true;

    @JsonPropertyDescription("Timestamp when the configuration was deleted")
    @JsonIgnore
    private Instant deletedAt;

    @JsonPropertyDescription("User/system who deleted this configuration")
    private String deletedBy;

    @JsonProperty("deprecated")
    @JsonAlias("deprecated")
    private Boolean deprecated;

    @JsonProperty("lastUpdateSemantic")
    @JsonAlias("lastUpdateSemantic")
    private Boolean lastUpdateSemantic;

    @JsonProperty("changeReason")
    @JsonAlias("changeReason")
    private String changeReason;

    @JsonProperty("validated")
    @JsonAlias("validated")
    private Boolean validated;

    @JsonIgnore
    @JsonPropertyDescription("Identifier of the user or system that last modified this configuration")
    private String updatedBy;

    @JsonPropertyDescription("Timestamp when the configuration was last modified")
    @JsonIgnore
    private Instant updatedAt;
}
