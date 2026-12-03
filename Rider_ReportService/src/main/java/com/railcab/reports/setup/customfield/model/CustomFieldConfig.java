package com.railcab.reports.setup.customfield.model;

import java.time.Instant;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.customfield.dto.CustomFieldConfigData;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
//@AllArgsConstructor
@Document(collection = ReportsConstants.C002CUSTOMFIELDCONFIG)
@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CustomFieldConfig implements com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


	@JsonPropertyDescription("Unique identifier for the custom field configuration")
	@Id
	private String id;

	@JsonPropertyDescription("Name of the product to which this custom field configuration belongs")
	private String productName;

	@JsonPropertyDescription("List of custom field configuration entries associated with the product")
	private List<CustomFieldConfigData> customFieldConfigData;

	@JsonPropertyDescription("Indicates whether this custom field configuration is active")
	private Boolean active;

	@JsonPropertyDescription("Identifier of the user or system that created this configuration")
	private String createdBy;

	@JsonPropertyDescription("Timestamp when the custom field configuration was created")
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

	public CustomFieldConfig(String id, String productName, List<CustomFieldConfigData> customFieldConfigData) {

		this.id = id;
		this.productName = productName;
		this.customFieldConfigData = customFieldConfigData;
	}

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
