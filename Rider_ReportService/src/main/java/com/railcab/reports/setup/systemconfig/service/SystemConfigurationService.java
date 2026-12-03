package com.railcab.reports.setup.systemconfig.service;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper.SaveAction;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.customfield.dto.CustomFieldExcelUploadResponse;
import com.railcab.reports.setup.systemconfig.dto.ProductInfoDTO;
import com.railcab.reports.exceptions.DataNotFoundException;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.datasources.model.DatabaseConfig;
import com.railcab.reports.generation.storage.file.model.FileStorageInfo;
import com.railcab.reports.notification.model.MailConfig;

/**
 * Service interface responsible for managing System Configuration records used
 * across the Reporting Engine and associated modules.
 *
 * <p>
 * This service provides CRUD operations, product-level configuration lookup,
 * module-level configuration fetch, delivery channel retrieval, and validation
 * utilities for SFTP, SMTP, and cloud storage integrations.
 * </p>
 *
 * <p>
 * It acts as the central access point for:
 * <ul>
 * <li>System configuration onboarding</li>
 * <li>Product â†’ configuration mapping</li>
 * <li>Provider-specific configuration parsing</li>
 * <li>Runtime validation for external services (File Storage, SMTP, Mail
 * Providers)</li>
 * </ul>
 * </p>
 */
public interface SystemConfigurationService {

	/**
	 * Updates an existing SystemConfiguration identified by the given ID.
	 *
	 * @param id            the unique identifier of the configuration.
	 * @param updatedConfig the updated configuration payload.
	 * @return the updated SystemConfiguration instance.
	 */
	SystemConfiguration update(String id, SystemConfiguration updatedConfig, SaveAction action,
			String updEncryptionIndex);

	/**
	 * Retrieves all system configurations with pagination support.
	 *
	 * @param pageable object containing page number, size, and sorting options.
	 * @return a paginated list of SystemConfiguration records.
	 */
	Page<SystemConfiguration> getAll(Pageable pageable);

	/**
	 * Retrieves a SystemConfiguration by its ID.
	 *
	 * @param id unique identifier of the configuration.
	 * @return Optional containing the configuration if found, empty otherwise.
	 */
	Optional<SystemConfiguration> getById(String id, String updEncryptionIndex);

	SystemConfiguration getById(String id);

	/**
	 * Retrieves a SystemConfiguration by associated module name, such as SWITCH,
	 * REPORTS, C&S, DISPUTES etc.
	 *
	 * @param moduleName the module for which config must be fetched.
	 * @return Optional containing the configuration if found.
	 */
	Optional<SystemConfiguration> getByModuleName(String moduleName);

	/**
	 * Deletes a SystemConfiguration by ID.
	 *
	 * @param id the unique identifier of the record to delete.
	 * @return true if record was deleted successfully, false otherwise.
	 */
	SystemConfiguration deleteConfigById(String id);

	/**
	 * Fetches product names that are NOT YET configured (filtered list). Used when
	 * configuring reports per product.
	 *
	 * @return list of available product info DTOs.
	 */
	List<ProductInfoDTO> getAllFilteredProductNames();

	/**
	 * Returns all product names configured in SystemConfiguration, mapped to
	 * ProductInfoDTO objects.
	 *
	 * @return list of product info DTOs.
	 */
	List<ProductInfoDTO> getAllProductNames();

	/**
	 * Fetches SystemConfiguration by product name.
	 *
	 * @param productName the product for which configuration is requested.
	 * @return the matching SystemConfiguration object.
	 */
	SystemConfiguration fetchByProductName(String productName);

	/**
	 * Returns list of delivery channels configured for a given product, for
	 * example: SMTP, MAILGUN, API, WEBHOOK.
	 *
	 * @param productName the target product.
	 * @return list of available delivery channels.
	 */
	List<String> fetchDeliveryChannels(String productName);
	
	
	/**
	 * Returns list of delivery channels configured for a given product, for
	 * example: SFTP, CLOUD.
	 *
	 * @param productName the target product.
	 * @return list of available delivery channels.
	 */
	List<String> fetchStorageChannels(String productName);

	/**
	 * Dynamically maps an incoming request object to a provider-specific class
	 * using the configured provider type (S3, AzureBlob, GCP, LocalStorage etc.).
	 *
	 * @param providerType  the name of the provider.
	 * @param mapper        Jackson ObjectMapper instance.
	 * @param requestObject generic request payload.
	 * @return a strongly typed provider configuration object.
	 */
	Object mapToProviderClass(String providerType, ObjectMapper mapper, Object requestObject);

	/**
	 * Validates File Storage configuration such as:
	 * <ul>
	 * <li>S3 access key/secret test</li>
	 * <li>Azure Blob container validation</li>
	 * <li>GCP bucket test</li>
	 * <li>Local path accessibility check</li>
	 * </ul>
	 *
	 * @param storage FileStorageInfo object.
	 * @return validation response indicating success or failure.
	 */
	CommonResponseObject validateStorage(FileStorageInfo storage);

	/**
	 * Validates Mail provider details (MailGun, SES, internal SMTP relay etc.)
	 * except the SMTP transport session test.
	 *
	 * @param mailConfig mail configuration object.
	 * @return validation result.
	 */
	CommonResponseObject validateMail(MailConfig mailConfig);

	/**
	 * Validates SMTP server connectivity, authentication credentials, and ability
	 * to open a valid SMTP session.
	 *
	 * @param mailConfig mail configuration.
	 * @return validation response.
	 */
	CommonResponseObject validateSmtp(MailConfig mailConfig);

	/**
	 * Rolls back the system configuration for a given product to a specified
	 * version.
	 *
	 * <p>
	 * This method restores a previously saved configuration version, making it the
	 * active configuration for the product. It is typically used to recover from
	 * incorrect or failed configuration updates.
	 * </p>
	 *
	 * @param productName the unique identifier of the product whose system
	 *                    configuration needs to be rolled back
	 * @param version     the target configuration version to roll back to; must be
	 *                    a positive integer
	 * @return the rolled-back {@link SystemConfiguration} that is now active
	 *
	 * @throws IllegalArgumentException if the input parameters are invalid or
	 *                                  rollback rules are violated
	 * @throws DataNotFoundException    if the product or the specified
	 *                                  configuration version does not exist
	 */
	SystemConfiguration rollbackSystemConfig(String productName, Integer version);

	/**
	 * Creates a new SystemConfiguration record.
	 *
	 * @param config the configuration object to be saved.
	 * @return the created configuration.
	 */
    SystemConfiguration createOrUpdateSystemConfiguration(SystemConfiguration config, SaveAction action,
                                                          String updEncryptionIndex);

	/**
	 * Creates or updates a {@link CustomFieldConfig} by processing a previously
	 * uploaded Excel file containing custom field metadata.
	 *
	 * <p>
	 * The provided {@link FileUploadMetadata} represents an uploaded Excel document
	 * (typically stored in a document management system or object storage) that
	 * defines custom reporting fields. Each sheet in the Excel file corresponds to
	 * a source collection, and each row defines a field with attributes such as
	 * field name, header name, data type, sensitivity, and filterability.
	 * </p>
	 *
	 * <p>
	 * This method reads the file referenced by the metadata, validates the Excel
	 * structure, converts the contents into domain objects, applies the supplied
	 * version, and persists the configuration as the latest
	 * {@link CustomFieldConfig} for the specified product.
	 * </p>
	 *
	 * @param file        metadata of the uploaded Excel file containing custom
	 *                    field definitions (including storage location and name)
	 * @param productName the product identifier for which the custom field
	 *                    configuration is being saved
	 * @param version     the version number to be assigned to the generated
	 *                    CustomFieldConfig
	 * @return the persisted {@link CustomFieldConfig} created from the Excel data
	 * @throws IOException if the file cannot be accessed or parsed
	 */
    CustomFieldExcelUploadResponse saveFromExcel(FileUploadMetadata file, String productName, Integer version,
                                                 DatabaseConfig databaseConfig, Object collections) throws IOException;

}
