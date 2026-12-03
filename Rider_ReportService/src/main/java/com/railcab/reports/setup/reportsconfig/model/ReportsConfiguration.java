package com.railcab.reports.setup.reportsconfig.model;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;

import javax.validation.constraints.Size;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

@Document(collection = ReportsConstants.C004REPORTSCONFIGURATION)
@Data
@EqualsAndHashCode(callSuper = false)
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true, allowGetters = true)
public class ReportsConfiguration implements Serializable, com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


	private static final long serialVersionUID = 1L;

	@JsonPropertyDescription("Unique identifier for the product-level report configuration.")
	@Id
	private String id;

	@JsonPropertyDescription("Product name for which the reports are configured (e.g., ACQUIRING, ISSUING).")
	@NotEmpty(message = "Product name cannot be empty")
	@Size(min = 3, max = 100)
	private String productName;

	@JsonPropertyDescription("List of report specifications available for this product.")
	@NotEmpty(message = "At least one report must be configured")
	private List<ReportSpec> reportSpecifications;

	private String createdBy;
	@JsonIgnore
	private Instant createdAt;

	private String updatedBy;
	@JsonIgnore
	private Instant updatedAt;

	private Integer version;
	private Boolean active;
	private Boolean deprecated;

	private Boolean isDeleted;
	@JsonIgnore
	private Instant deletedAt;

	private String deletedBy;

	

}


