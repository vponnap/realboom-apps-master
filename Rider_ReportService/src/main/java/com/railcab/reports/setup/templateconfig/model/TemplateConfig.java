package com.railcab.reports.setup.templateconfig.model;

import java.io.Serializable;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

import org.springframework.data.mongodb.core.mapping.Document;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import com.railcab.reports.constants.EnumHelper.MaskingStrategy;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.constants.EnumHelper.TemplateOwnerType;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Document(collection = ReportsConstants.C003TEMPLATECONFIG)
@JsonIgnoreProperties(ignoreUnknown = true)
public class TemplateConfig implements Serializable, com.railcab.reports.tenant.TenantOwned {
    /** Organization (tenant) that owns this record; stamped by the persistence layer, never taken from a request. */
    @org.springframework.data.mongodb.core.index.Indexed
    @com.fasterxml.jackson.annotation.JsonProperty(access = com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    private String ownerTenantId;


	private static final long serialVersionUID = 1L;

	/* ========================= CORE IDENTIFIERS ========================= */

	@JsonPropertyDescription("Unique identifier of the template configuration.")
	private String id;

	@JsonPropertyDescription("Human-readable name of the template.")
	@NotBlank(message = "Template name is required")
	@Size(min = 3, max = 100)
	private String templateName;

	@JsonPropertyDescription("Description explaining the purpose and usage of this template.")
	@NotBlank(message = "Description is required")
	@Size(min = 10, max = 500)
	private String description;

	@JsonPropertyDescription("Report output format supported by this template (PDF / XLSX).")
	@NotNull(message = "Report format is required")
	private ReportFormatEnum reportFormat;

	@JsonPropertyDescription("Product name to which this template belongs.")
	private String productName;

	@JsonPropertyDescription("Flag indicating whether a logo should be included in the report.")
	private Boolean includeLogo;

	@JsonPropertyDescription("Static logo path if dynamic branding is not enabled.")
	private String logoPath;

	/* ========================= PDF SPECIFICATIONS ========================= */

	@JsonPropertyDescription("Paper size for PDF reports (A4, A3, Letter, etc.).")
	@NotBlank(message = "Paper size is required")
	private String paperSize;

	@JsonPropertyDescription("Page orientation for PDF reports (PORTRAIT / LANDSCAPE).")
	private String orientation;

	@JsonPropertyDescription("Font family used across the PDF report.")
	@NotBlank(message = "Font family is required")
	private String fontFamily;

	@JsonPropertyDescription("Font size used for the report title.")
	private Integer titleFontSize;

	@JsonPropertyDescription("Font size used for table headers in PDF.")
	private Integer headerFontSize;

	@JsonPropertyDescription("Font size used for table body content in PDF.")
	private Integer bodyFontSize;

	@JsonPropertyDescription("Font size used for watermark text in PDF.")
	private Integer watermarkFontSize;

	@JsonPropertyDescription("Uploaded logo asset metadata used in the report.")
	private FileUploadMetadata logoAsset;

	@JsonPropertyDescription("Text displayed in the header section of the PDF.")
	private String headerText;

	@JsonPropertyDescription("Flag to display report generation date in the PDF.")
	private Boolean showGeneratedDate;

	@JsonPropertyDescription("Flag to display page numbers in the PDF.")
	private Boolean showPageNumber;

	@JsonPropertyDescription("Watermark text displayed across PDF pages.")
	private String watermarkText;

	@JsonPropertyDescription("Page margin configuration (top, bottom, left, right) in pixels.")
	private Map<String, Integer> margins;

	@JsonPropertyDescription("Footer text displayed at the bottom of each PDF page.")
	private String footerText;

	@JsonPropertyDescription("Enable alternating row colors for better readability.")
	private Boolean rowStriping;

	@JsonPropertyDescription("Background color applied to table headers in PDF.")
	private String headerBgColor;

	@JsonPropertyDescription("Border color used for table cells in PDF.")
	private String borderColor;

	@JsonPropertyDescription("Background color used for alternate rows in PDF.")
	private String rowStripColor;

	@JsonPropertyDescription("Flag to display summary section in the report.")
	private boolean showSummary;

	/* ========================= XLS SPECIFICATIONS ========================= */

	@JsonPropertyDescription("Background color for header row in XLS sheet.")
	private String xlsheaderBgColor;

	@JsonPropertyDescription("Border style applied to XLS cells.")
	private String borderStyle;

	@JsonPropertyDescription("Font size used for header cells in XLS.")
	private Integer xlsHeaderFontSize;

	@JsonPropertyDescription("Font size used for body cells in XLS.")
	private Integer xlsBodyFontSize;

	@JsonPropertyDescription("Font family used for header cells in XLS.")
	private String xlsHeaderFontFamily;

	@JsonPropertyDescription("Font family used for body cells in XLS.")
	private String xlsBodyFontFamily;

	@JsonPropertyDescription("Name of the Excel sheet.")
	@NotBlank(message = "Sheet name is required")
	@Size(max = 31)
	private String sheetName;

	@JsonPropertyDescription("Freeze the header row in the Excel sheet.")
	private boolean freezeHeaderRow;

	@JsonPropertyDescription("Automatically adjust column widths based on content.")
	private boolean autoFitColumns;

	@JsonPropertyDescription("Wrap text within Excel cells.")
	private boolean wrapText;

	@JsonPropertyDescription("Enable borders for all Excel cells.")
	private boolean cellBorder;

	@JsonPropertyDescription("Render Excel header row text in bold.")
	private boolean headerBold;

	@JsonPropertyDescription("Include a totals row at the bottom of the Excel sheet.")
	private boolean includeTotalsRow;

	/*
	 * ========================= TEMPLATE OWNERSHIP & TENANCY
	 * =========================
	 */

	@JsonPropertyDescription("Tenant identifier (PSP / Organization) owning this template.")
	private String tenantId;

	@JsonPropertyDescription("Owner type of the template (SYSTEM / PRODUCT / MERCHANT).")
	private TemplateOwnerType ownerType;

	@JsonPropertyDescription("Identifier of the owner (merchantId or userId).")
	private String ownerId;

	/*
	 * ========================= TEMPLATE VERSIONING & GOVERNANCE
	 * =========================
	 */

	@JsonPropertyDescription("Version number of the template for governance and rollback.")
	private Integer version;

	@JsonPropertyDescription("Indicates whether the template is currently active.")
	private Boolean active;

	@JsonPropertyDescription("Indicates whether the template is deprecated.")
	private Boolean deprecated;

	@JsonPropertyDescription("User who created this template.")
	private String createdBy;

	@JsonPropertyDescription("Timestamp when the template was created.")
	@JsonIgnore
	private Instant createdAt;

	@JsonPropertyDescription("User who last modified this template.")
	private String updatedBy;

	@JsonPropertyDescription("Timestamp of the last modification.")
	@JsonIgnore
	private Instant updatedAt;

	/*
	 * ========================= TEMPLATE REUSABILITY CONTROLS
	 * =========================
	 */

	@JsonPropertyDescription("Indicates whether this template can be reused across reports.")
	private Boolean reusable;

	@JsonPropertyDescription("Flag indicating whether customization is allowed on this template.")
	private Boolean allowCustomization;

	@JsonPropertyDescription("List of template attributes that are allowed to be overridden.")
	private Set<String> allowedOverrides;

	/*
	 * ========================= REPORT TYPE COMPATIBILITY =========================
	 */

	@JsonPropertyDescription("Supported report layout types for this template (SUMMARY, DETAIL, AGGREGATED, etc.).")
	private Set<ReportTypeEnum> supportedReportTypes;

	/* ========================= DYNAMIC BRANDING ========================= */

	@JsonPropertyDescription("Enable dynamic branding based on merchant profile.")
	private Boolean dynamicBranding;

	/*
	 * ========================= SECURITY & SENSITIVE RENDERING
	 * =========================
	 */

	@JsonPropertyDescription("Default masking strategy applied to sensitive fields in the report.")
	private MaskingStrategy defaultMaskingStrategy;

	/**
	 * Future use
	 */

	@JsonPropertyDescription("Stable system identifier for the template (immutable).")
	private String templateCode;

	@JsonPropertyDescription("Indicates whether last update caused a semantic change.")
	private Boolean lastUpdateSemantic;

	@JsonPropertyDescription("Reason for the last template change.")
	private String changeReason;

	@JsonPropertyDescription("Indicates whether template has passed validation checks.")
	private Boolean validated;

	@JsonPropertyDescription("Marks the template as soft deleted")
	private Boolean isDeleted = false;

	@JsonPropertyDescription("Timestamp when the template was archived/deleted")
	@JsonIgnore
	private Instant deletedAt;

	@JsonPropertyDescription("User/system who archived/deleted the template")
	private String deletedBy;

	@JsonPropertyDescription("Timezone to use when rendering generated date in reports")
	private String renderTimeZone; // default → businessTimeZone


	@JsonPropertyDescription("Locale used for date and number formatting")
	private String locale; // en_US, fr_FR, ja_JP

	/* ========================= HTML TEMPLATES (templateKind = HTML) ========================= */

	@JsonPropertyDescription("Kind of template: STYLE (styles for the code-built PDF/Excel, the default for every "
			+ "existing template) or HTML (an HTML + CSS page with placeholders, rendered to PDF only).")
	private TemplateKind templateKind;

	@JsonPropertyDescription("HTML template body (templateKind = HTML): a complete HTML document or fragment, CSS in "
			+ "<style>. Placeholders are Mustache ({{reportName}}, {{#rows}}...{{/rows}}); values are HTML-escaped. "
			+ "Omitted from list responses.")
	private String htmlBody;

	@JsonPropertyDescription("SHA-256 (hex) of the stored HTML body; set by the server (any value sent is replaced).")
	private String htmlBodySha256;

	@JsonPropertyDescription("Size of the stored HTML body in UTF-8 bytes; set by the server (any value sent is replaced).")
	private Integer htmlBodyBytes;

	@JsonPropertyDescription("Non-blocking findings from the last save of the HTML body (for example unknown "
			+ "placeholders); set by the server (any value sent is replaced).")
	private java.util.List<String> htmlWarnings;

	/**
	 * The template's kind; a template stored before the kind existed (no value) is a {@link TemplateKind#STYLE}
	 * template.
	 *
	 * @return the kind, never {@code null}
	 */
	public TemplateKind getTemplateKind() {
		return templateKind == null ? TemplateKind.STYLE : templateKind;
	}

	/** @return whether this is an administrator-written HTML template */
	@JsonIgnore
	public boolean isHtmlTemplate() {
		return getTemplateKind() == TemplateKind.HTML;
	}

}
