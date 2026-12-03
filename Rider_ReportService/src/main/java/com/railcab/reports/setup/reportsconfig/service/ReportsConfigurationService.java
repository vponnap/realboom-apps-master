package com.railcab.reports.setup.reportsconfig.service;

import java.util.List;
import java.util.Optional;

import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.railcab.reports.setup.reportsconfig.dto.ReportFormatInfoDTO;
import com.railcab.reports.generation.exception.ReportNotFoundException;
import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

/**
 * Service responsible for managing Report Configuration records for the
 * Reporting Engine. These configurations determine:
 * <ul>
 * <li>Available report formats (PDF/XLSX/CSV)</li>
 * <li>Field mappings and template settings</li>
 * <li>Product-level reporting configurations</li>
 * </ul>
 *
 * This service supports full CRUD operations and pagination for report
 * configuration management.
 */
public interface ReportsConfigurationService {

	/**
	 * Creates and persists a new {@link ReportsConfiguration} entry.
	 *
	 * @param config the configuration object to create.
	 * @return the created configuration with generated identifiers.
	 */
    ReportsConfiguration createOrUpdateReportConfiguration(ReportsConfiguration config, boolean autoSave);

	/**
	 * Updates an existing {@link ReportsConfiguration} identified by its ID.
	 * <p>
	 * Only the provided fields in {@code updatedConfig} should be modified.
	 *
	 * @param id            the configuration ID to update.
	 * @param updatedConfig the updated configuration object.
	 * @return the updated {@link ReportsConfiguration} object.
	 */
	ReportsConfiguration updateReportConfiguration(String id, ReportsConfiguration updatedConfig);

	/**
	 * Fetches a report configuration by its identifier.
	 *
	 * @param id the configuration ID.
	 * @return an {@link Optional} containing the configuration if found.
	 */
	ReportsConfiguration getReportConfigurationById(String id);

	/**
	 * Deletes a report configuration by its ID.
	 *
	 * @param id the configuration ID to delete.
	 * @return true if the configuration was successfully deleted; false otherwise.
	 */
	boolean deleteConfigById(String id);

	/**
	 * Returns all report configurations in a paginated format.
	 *
	 * @param pageable pagination and sorting information.
	 * @return a paginated list of {@link ReportsConfiguration} entries.
	 */
	Page<ReportsConfiguration> getAllReportConfigurations(Pageable pageable);

	/**
	 * Retrieves the supported report formats (e.g., PDF, CSV, XLSX) for a given
	 * product.
	 *
	 * <p>
	 * The returned list contains DTOs describing:
	 * <ul>
	 * <li>Format name</li>
	 * <li>Display label</li>
	 * <li>Additional format metadata</li>
	 * </ul>
	 *
	 * @param productName the product for which format information is requested.
	 * @return a list of supported report formats.
	 */
	List<ReportFormatInfoDTO> getReportFormats(String productName);

	/**
	 * Rolls back a report definition to a specified historical version.
	 *
	 * <p>
	 * Rollback behavior:
	 * <ul>
	 * <li>Does NOT overwrite existing report history.</li>
	 * <li>Does NOT reuse old version numbers.</li>
	 * <li>Creates a NEW report version using the selected historical snapshot.</li>
	 * </ul>
	 *
	 * <p>
	 * Version lineage example:
	 * 
	 * <pre>
	 * v1 â†’ v2 â†’ v3 â†’ v4 (rollback copy of v1)
	 * </pre>
	 *
	 * <p>
	 * Audit guarantees:
	 * <ul>
	 * <li>Execution records referencing older versions remain valid.</li>
	 * <li>History remains immutable.</li>
	 * </ul>
	 *
	 * @param reportCode    stable system identifier of the report
	 * @param targetVersion historical version to restore
	 * @return newly created {@link ReportSpec} representing the rolled-back version
	 *
	 * @throws IllegalArgumentException if report or history version is not found
	 * @throws RuntimeException         if snapshot deserialization fails
	 */
    ReportSpec rollbackReport(String reportCode, Integer targetVersion);

	/**
	 * Deletes a report specification identified by the given product name and
	 * report code.
	 *
	 * <p>
	 * This operation performs a logical or physical deletion (based on
	 * implementation) of the report configuration associated with the specified
	 * product. It is typically used when a report is no longer required or needs to
	 * be permanently removed from the system.
	 * </p>
	 *
	 * @param productName the name of the product to which the report specification
	 *                    belongs
	 * @param reportCode  the unique code identifying the report specification
	 * @return the deleted {@link ReportSpec} instance, containing the last
	 *         persisted state before deletion
	 * @throws IllegalArgumentException if {@code productName} or {@code reportCode}
	 *                                  is null or empty
	 * @throws ReportNotFoundException  if no report specification is found for the
	 *                                  given inputs
	 */
    ReportSpec deleteReportSpec(String productName, String reportCode);

	/**
	 * Retrieves the Report Configuration for a specific product.
	 *
	 * @param productName the product identifier
	 * @return the corresponding {@link ReportsConfiguration}, or {@code null} if not
	 *         found
	 */
	ReportsConfiguration getConfigByProductName(String productName);

}
