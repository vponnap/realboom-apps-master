package com.railcab.reports.generation.storage.file.model;

import java.io.Serializable;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.google.auto.value.AutoValue.Builder;
import com.railcab.reports.constants.EnumHelper.FileStatusEnum;
import com.railcab.reports.constants.ReportsConstants;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Document(collection = ReportsConstants.C006FILEUPLOADMETADATA)
@Data
@EqualsAndHashCode(callSuper = false)
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Builder
@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true, allowGetters = true)
public class FileUploadMetadata implements Serializable, com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


	private static final long serialVersionUID = -2344530989774520757L;

	@JsonPropertyDescription("Primary identifier of the file upload metadata document")
	@Id
	private String id;

	@JsonPropertyDescription("Name of the product or module associated with the uploaded report")
	private String productName;

	@JsonPropertyDescription("Name of the generated report file")
	private String fileName;

	private String title;

	private String versionId;

	@JsonPropertyDescription("Absolute or relative path where the report file is stored")
	private String filePath;

	@JsonPropertyDescription("Current status of the report file generation")
	private FileStatusEnum fileStatus;

	@JsonPropertyDescription("Date on which the report file was generated")
	private String fileUploadedDate;

	@JsonPropertyDescription("Time at which the report file was generated")
	private String fileUploadedTime;
}
