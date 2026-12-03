package com.railcab.reports.setup.audit.model;

import java.io.Serializable;
import java.time.Instant;

import com.railcab.reports.setup.audit.dto.TraceInfo;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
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
@JsonIgnoreProperties(ignoreUnknown = true)
@Document(collection = ReportsConstants.C011_AUDIT_LOG)
public class AuditLogEntry implements Serializable, com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


	private static final long serialVersionUID = 1L;

	@Id
	private String id;

	@JsonPropertyDescription("User identifier resolved from JWT claim.")
	private String userId;

	@JsonPropertyDescription("Action performed (HTTP method).")
	private String action;

	@JsonPropertyDescription("Targeted resource (request URI).")
	private String resource;

	@JsonPropertyDescription("Timestamp when the action occurred.")
	private Instant timestamp;

	@JsonPropertyDescription("Client IP address.")
	private String ip;

	@JsonPropertyDescription("Logical collection or batch identifier associated with the request.")
	private String collectionId;

	@JsonPropertyDescription("Logical object classification for the audit entry (e.g., global, reports, settlement).")
	private String objectClass;

	@JsonPropertyDescription("Indicates whether the request was successfully processed.")
	private Boolean isSuccess;

	@JsonPropertyDescription("Date and time when the audit entry was logged into the system.")
	private Instant loggedDateTime;

	@JsonPropertyDescription("Detailed trace information of the HTTP request and response.")
	private TraceInfo trace;

	@JsonPropertyDescription("Base64-encoded request payload body.")
	private String requestBody;

	@JsonPropertyDescription("Base64-encoded response payload body.")
	private String responseBody;
}
