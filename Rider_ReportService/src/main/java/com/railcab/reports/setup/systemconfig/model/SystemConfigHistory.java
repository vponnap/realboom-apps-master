package com.railcab.reports.setup.systemconfig.model;

import java.io.Serializable;
import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.reports.constants.ReportsConstants;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * History collection to store snapshots of SystemConfiguration for versioning
 * and rollback support.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = ReportsConstants.C007SYSTEMCONFIG_HISTORY)
public class SystemConfigHistory implements Serializable, com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


	private static final long serialVersionUID = 1L;

	@Id
	private String id;

	/**
	 * Product name of the system configuration.
	 */
	@Indexed
	private String productName;

	/**
	 * Version of the SystemConfiguration snapshot.
	 */
	@Indexed
	private Integer version;

	/**
	 * JSON snapshot of SystemConfiguration at this version.
	 */
	private String snapshotJson;

	/**
	 * When this change happened.
	 */
	private Instant changedAt;

	/**
	 * Reason for change (create/update/rollback).
	 */
	private String changeReason;
}
