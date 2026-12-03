package com.railcab.reports.setup.templateconfig.service;

import java.io.IOException;
import java.util.List;

import com.railcab.reports.setup.customfield.model.CustomFieldConfig;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import com.railcab.reports.setup.templateconfig.model.TemplateConfig;

/**
 * Service interface responsible for managing Template Configuration (PDF/XLSX)
 * settings used by the Reporting Engine.
 * <p>
 * This service provides CRUD operations for template configurations as well as
 * a real-time PDF preview generation feature. A TemplateConfig defines the
 * visual rendering properties such as margins, font family, header/footer
 * content, watermark, colors, row striping, and other layout rules applied
 * during report generation.
 * </p>
 * <p>
 * Typical responsibilities of this service include:
 * </p>
 * <ul>
 * <li>Creating and updating template configurations</li>
 * <li>Fetching template records</li>
 * <li>Soft or hard deletion of templates</li>
 * <li>Generating preview PDFs for UI preview purposes</li>
 * </ul>
 */
public interface TemplateConfigService {

	/**
	 * Creates a new TemplateConfig record.
	 * 
	 * @param spec the template configuration payload.
	 * @return the saved TemplateConfig instance.
	 */
	TemplateConfig create(TemplateConfig spec);

	/**
	 * Retrieves a TemplateConfig by its unique identifier.
	 * 
	 * @param id the ID of the template.
	 * @return the TemplateConfig if found.
	 */
	TemplateConfig getById(String id);

	/**
	 * Retrieves all TemplateConfig records with pagination.
	 * 
	 * @param pageable page index, size, and sorting options.
	 * @return a paginated list of TemplateConfig records.
	 */
	Page<TemplateConfig> getAll(Pageable pageable);

	/**
	 * Updates an existing TemplateConfig.
	 * 
	 * @param updatedSpec the updated template configuration object.
	 * @return the updated TemplateConfig.
	 */
	TemplateConfig update(TemplateConfig updatedSpec);

	/**
	 * Deletes a TemplateConfig record by ID.
	 * 
	 * @param id the ID of the template to delete.
	 * @return isDeleted true if deletion was successful, isDeleted false otherwise.
	 */
	TemplateConfig deleteById(String id);

	/**
	 * Generates a real-time PDF preview based on the given TemplateConfig.
	 * <p>
	 * This is mainly used by the UI to show a live preview when the user edits
	 * template properties (fonts, margins, colors, header/footer, etc.).
	 * </p>
	 * 
	 * @param req the template configuration containing rendering settings.
	 * @return a PDF (as byte array) that reflects the given template rules.
	 * @throws IOException when resource loading or PDF generation fails.
	 */
	byte[] generatePreview(TemplateConfig req) throws IOException;

	/**
	 * Rolls back a template configuration to a specified historical version.
	 * <p>
	 * IMPORTANT BEHAVIOR:
	 * <ul>
	 * <li>This method does <b>NOT</b> overwrite or move any existing history
	 * records.</li>
	 * <li>Rollback creates a <b>new template version</b> whose content matches the
	 * selected historical version.</li>
	 * <li>All previous versions remain immutable in {@code TemplateConfigHistory}
	 * for audit.</li>
	 * </ul>
	 * <p>
	 * Rollback flow:
	 * <ol>
	 * <li>Fetch the currently active {@link TemplateConfig}.</li>
	 * <li>Load the target version snapshot from {@code TemplateConfigHistory}.</li>
	 * <li>Recreate a new {@link TemplateConfig} using the snapshot content.</li>
	 * <li>Increment the version number (rollback is a semantic change).</li>
	 * <li>Persist the new version as the active template.</li>
	 * </ol>
	 * <p>
	 * Audit & Safety Guarantees:
	 * <ul>
	 * <li>Execution history remains valid and traceable.</li>
	 * <li>No historical configuration is deleted or modified.</li>
	 * <li>Version lineage is preserved (v1 → v2 → v3 → v4).</li>
	 * </ul>
	 * 
	 * @param templateId    the unique identifier of the template to be rolled back
	 * @param targetVersion the historical version number to restore from history
	 * @return the newly created {@link TemplateConfig} representing the rolled-back
	 *         version
	 * @throws IllegalArgumentException if the template does not exist or the target
	 *                                  version is not found in history
	 * @throws RuntimeException         if deserialization or persistence fails
	 */
    TemplateConfig rollbackTemplate(String templateId, Integer targetVersion);

	/**
	 * Retrieves the Template Configuration for a specific product.
	 *
	 * @param productName the product identifier
	 * @return the corresponding {@link TemplateConfig}, or {@code null} if not
	 *         found
	 */
	List<TemplateConfig> getTemplatesByProductName(String productName);

	/**
	 * Creates an HTML template (templateKind HTML, PDF output only). The body is checked first: required, within the
	 * size limit, valid placeholder syntax, and nothing the sanitiser would remove. The body is stored as written,
	 * with its SHA-256, size and non-blocking warnings; the change is recorded in the audit trail (hash and size only).
	 *
	 * @param template template fields including {@code htmlBody}
	 * @return the saved template
	 * @throws com.railcab.reports.htmltemplate.domain.HtmlTemplateValidationException when the body is not acceptable
	 */
	TemplateConfig createHtml(TemplateConfig template);

	/**
	 * Updates an HTML template: body, page setup, description, render time zone, locale, active flag. Product, name and
	 * kind cannot change. A change of body or page setup is a semantic change (history snapshot, version + 1).
	 *
	 * @param updatedSpec fields to change; {@code id} is required, omitted fields keep their value
	 * @return the updated template
	 * @throws com.railcab.reports.htmltemplate.domain.TemplateKindMismatchException when the template is not HTML
	 */
	TemplateConfig updateHtml(TemplateConfig updatedSpec);

	/**
	 * Soft-deletes an HTML template and records it in the audit trail.
	 *
	 * @param id template id
	 * @return the deleted template
	 * @throws com.railcab.reports.htmltemplate.domain.TemplateKindMismatchException when the template is not HTML
	 */
	TemplateConfig deleteHtml(String id);
}
