package com.railcab.reports.setup.systemconfig.model;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.railcab.reports.constants.ReportsConstants;

import lombok.Data;

@Document(collection = ReportsConstants.C015_TEMPSTORAGE)
@Data
public class TempStorage implements Serializable, com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


	/**
	 * 
	 */
	private static final long serialVersionUID = 6915199071345409609L;

	@Id
	private String id;
	private Map<String, Object> kvObj;
	private LocalDateTime dataTimeStampOfCreation;

	@JsonIgnore
	public void addObjectToKV(String key, Object o) {
		if (this.kvObj == null) {
			this.kvObj = new LinkedHashMap<String, Object>();
		}
		this.kvObj.put(key, o);
	}

}
