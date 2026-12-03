package com.railcab.reports.setup.customfield.service;

import java.util.List;
import java.util.Map;

import com.railcab.reports.setup.customfield.dto.CustomFieldConfigRequest;
import com.railcab.reports.setup.customfield.model.CustomFieldConfig;

/**
 * Service interface for managing {@link CustomFieldConfig} definitions used
 * across reporting modules. Custom field configurations allow products to
 * dynamically define additional fields for MongoDB collections, enabling
 * flexible reporting without backend code changes.
 *
 * <p>
 * Key responsibilities of this service include:
 * </p>
 * <ul>
 * <li>Creating and updating custom field configurations</li>
 * <li>Fetching configurations by product or identifier</li>
 * <li>Providing merge-resolved field definitions for a given product and
 * collection</li>
 * <li>Deleting obsolete custom configurations</li>
 * <li>Listing all configured custom fields for administrative use</li>
 * </ul>
 *
 * <p>
 * Implementations should ensure validation of product names, collection names,
 * field mappings, and uniqueness constraints to preserve data integrity and
 * prevent duplicate configurations.
 * </p>
 */
public interface CustomFieldConfigService {

	/**
	 * Persists a new custom field configuration for a given product and collection.
	 * The configuration typically includes field mappings, display names, data
	 * types, or transformation rules required by the reporting engine.
	 *
	 * @param request the configuration request containing product name, collection
	 *                name, and custom field definitions
	 * @return the saved {@link CustomFieldConfig} instance
	 */
	CustomFieldConfig saveCustomConfigs(CustomFieldConfig request);

	/**
	 * Updates an existing custom field configuration. Implementations should
	 * validate that the configuration exists before applying updates.
	 *
	 * @param request the updated configuration request containing the ID and
	 *                modified fields
	 * @return the updated {@link CustomFieldConfig}
	 */
	CustomFieldConfig updateCustomConfig(CustomFieldConfig request);

	/**
	 * Retrieves the custom field configuration for a specific product.
	 *
	 * @param productName the product identifier
	 * @return the corresponding {@link CustomFieldConfig}, or {@code null} if not
	 *         found
	 */
	CustomFieldConfig getConfigByProductName(String productName);

	/**
	 * Returns the effective set of fields for a product and a given MongoDB
	 * collection. This may combine:
	 * <ul>
	 * <li>Default collection fields</li>
	 * <li>Custom-defined fields for the product</li>
	 * <li>Any overrides or renaming rules defined in the configuration</li>
	 * </ul>
	 *
	 * @param productName    the product identifier
	 * @param collectionName the MongoDB collection name
	 * @return a map of field names and their metadata (type, label, mapping rules,
	 *         etc.)
	 */
	Map<String, Object> getFieldsByProductAndCollection(String productName, String collectionName);

	/**
	 * Deletes the custom field configuration with the given ID.
	 *
	 * @param id the identifier of the configuration
	 * @return {@code true} if deletion was successful, {@code false} if the
	 *         configuration does not exist
	 */
	CustomFieldConfig deleteConfigById(String id);

	/**
	 * Retrieves a custom field configuration by its unique identifier.
	 *
	 * @param id the configuration ID
	 * @return the corresponding {@link CustomFieldConfig}, or {@code null} if not
	 *         found
	 */
	CustomFieldConfig getConfigById(String id);

	/**
	 * Returns all custom field configurations in the system. Intended for
	 * administrative screens or batch synchronization processes.
	 *
	 * @return list of all {@link CustomFieldConfig} entities
	 */
	List<CustomFieldConfig> getAllConfigs();
	CustomFieldConfig getConfigIfExistsByProductName(String productName);
}
