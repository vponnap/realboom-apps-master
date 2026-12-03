package com.railcab.reports.setup.reportsconfig.model;

import java.io.Serializable;
import java.time.Instant;

import org.springframework.data.mongodb.core.mapping.Document;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.ReportsConstants;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Document(collection = ReportsConstants.C010_REPORTSPEC_HISTORY)
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ReportSpecHistory implements Serializable, com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


	@JsonPropertyDescription("Stable system identifier of the report definition")
	private String reportCode;

	@JsonPropertyDescription("Name of the product associated with the report")
	private String productName;

	@JsonPropertyDescription("Version number of the report specification at the time of change")
	private Integer version;

	@JsonPropertyDescription("JSON snapshot of the report specification captured at this version")
	private String snapshotJson;

	@JsonPropertyDescription("Identifier of the user or system that made the change")
	private String changedBy;

	@JsonPropertyDescription("Timestamp when the report specification was changed")
	private Instant changedAt;

	@JsonPropertyDescription("Reason for the change in the report specification")
	private String changeReason;
}

