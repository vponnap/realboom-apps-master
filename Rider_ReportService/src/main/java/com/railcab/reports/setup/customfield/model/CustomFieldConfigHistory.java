package com.railcab.reports.setup.customfield.model;

import java.time.Instant;
import java.util.List;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.customfield.dto.CustomFieldConfigData;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Document(collection = ReportsConstants.C008CUSTOMFIELDCONFIG_HISTORY)
public class CustomFieldConfigHistory implements com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


	@Id
	private String id;

	private String parentConfigId;

	private String productName;

	private Integer version;
	@JsonIgnore
	private Instant createdAt;

	@JsonIgnore
	private Instant archivedAt;

	private String archivedBy;

	private String snapshotJson;

}
