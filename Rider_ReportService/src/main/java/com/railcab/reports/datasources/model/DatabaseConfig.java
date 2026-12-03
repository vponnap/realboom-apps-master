package com.railcab.reports.datasources.model;

import java.io.Serializable;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.EnumHelper.DatabaseProvidersEnum;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;

import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Database configuration object used to hold database connection and
 * certificate information.
 * 
 * Annotations: - @Data: Lombok annotation to generate getters, setters,
 * toString, equals, and hashCode. - @NoArgsConstructor: Lombok annotation to
 * generate a no-argument constructor. - @AllArgsConstructor: Lombok annotation
 * to generate a constructor with all fields.
 * - @JsonInclude(JsonInclude.Include.NON_NULL): Jackson annotation to exclude
 * null fields when serializing to JSON.
 * 
 * Implements Serializable to allow object serialization.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DatabaseConfig implements Serializable {

	private static final long serialVersionUID = 1L;

	@JsonPropertyDescription("Database connection URI used to establish connectivity")
	@NotEmpty(message = "Database URI cannot be empty")
	private String databaseUri;

	@JsonPropertyDescription("Password for accessing the keystore, if applicable")
	private String keyStorePassword;

	@JsonPropertyDescription("Metadata for the PEM private key used for secure database authentication")
	private FileUploadMetadata pemPrivateKey;

	@JsonPropertyDescription("Metadata for the PEM certificate used for secure database authentication")
	private FileUploadMetadata pemCertificate;

	@JsonPropertyDescription("Name of the product associated with this database configuration")
	private String productName;

	@JsonPropertyDescription("Holds schema metadata for multiple collections under a product, including field definitions, "
			+ "data types, sensitivity indicators, and filter configuration, sourced from uploaded configuration files.")
	private FileUploadMetadata collectionFieldMetadata;

	@JsonPropertyDescription("Specifies the URI of the Dremio database endpoint used to establish a connection for query execution.")
	private String dremioDatabaseUri;

	@JsonPropertyDescription("Defines the username used to authenticate and authorize access to the Dremio database.")
	private String username;

	@JsonPropertyDescription("Contains the password associated with the specified Dremio user account for authentication purposes.")
	private String password;

	@JsonPropertyDescription("Indicates whether encryption (such as TLS/SSL) should be enabled when connecting to the Dremio database.")
	private Boolean useEncryption;

	@JsonPropertyDescription("Identifies the Dremio source or catalog name against which queries and operations will be performed.")
	private String source;

	@JsonPropertyDescription("Identifies the Dremio source or catalog name against which queries and operations will be performed.")
	private String catalogName;
	
	@JsonPropertyDescription("Database provider used by the product")
	private DatabaseProvidersEnum databaseProvider;

}
