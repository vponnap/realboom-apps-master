package com.railcab.reports.setup.templateconfig.model;

import java.io.Serializable;
import java.time.Instant;

import org.springframework.data.mongodb.core.mapping.Document;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.ReportsConstants;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Document(collection = ReportsConstants.C009TEMPLATECONFIG_HISTORY)
public class TemplateConfigHistory implements Serializable, com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


	private static final long serialVersionUID = 1L;

	/* ========================= IDENTITY ========================= */
	@JsonPropertyDescription("Reference ID of the original TemplateConfig.")
	private String templateId;

	@JsonPropertyDescription("Template name for identification.")
	private String templateName;

	@JsonPropertyDescription("Version number of the template at the time of snapshot.")
	private Integer version;

	/* ========================= SNAPSHOT ========================= */
	@JsonPropertyDescription("Complete JSON snapshot of TemplateConfig before modification.")
	private String snapshotJson;

	/* ========================= AUDIT ========================= */
	@JsonPropertyDescription("User who modified the template.")
	private String changedBy;

	@JsonPropertyDescription("Timestamp when the change occurred.")
	private Instant changedAt;

	@JsonPropertyDescription("Reason for change (optional, UI supplied).")
	private String changeReason;
}
