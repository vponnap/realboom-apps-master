package com.railcab.reports.htmltemplate.adapter.in.web;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.dto.CommonRequestObject;
import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.htmltemplate.application.HtmlTemplateApplicationService;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.service.TemplateConfigService;
import com.railcab.reports.util.web.ApiResponseHelper;
import com.railcab.reports.util.web.RequestMapperUtil;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Endpoints for HTML report templates, next to the existing style-template endpoints under
 * {@code /api/v1/reports/template-config}. Bodies use the service's {@code CommonRequestObject} envelope
 * ({@code {"requestObject": {...}}}) and answers use {@code CommonResponseObject}, like every other template call.
 *
 * <p>Each endpoint has its own privilege in the gateway catalogue (REPORTS_HTML_TEMPLATE_CREATE / _SAVE / _REMOVE /
 * _PREVIEW_CREATE / _GUIDE_READ), granted to nobody but SUPER_ADMIN by default. Reading templates stays on the existing
 * {@code /inq} and {@code /getAll} endpoints, which return the new fields for HTML templates.
 */
@RestController
@RequestMapping(HtmlTemplateApiPaths.BASE)
@Tag(name = HtmlTemplateApiPaths.TAG, description = "Administrator-written HTML + CSS templates rendered to PDF.")
public class HtmlTemplateController {

    private final TemplateConfigService templateConfigService;
    private final HtmlTemplateApplicationService htmlTemplates;

    public HtmlTemplateController(TemplateConfigService templateConfigService,
            HtmlTemplateApplicationService htmlTemplates) {
        this.templateConfigService = templateConfigService;
        this.htmlTemplates = htmlTemplates;
    }

    /**
     * Creates an HTML template. Required: {@code productName}, {@code templateName}, {@code htmlBody}; optional:
     * {@code description}, {@code paperSize}, {@code orientation}, {@code renderTimeZone}, {@code locale};
     * {@code reportFormat} defaults to (and must be) PDF.
     */
    @PostMapping(HtmlTemplateApiPaths.CREATE)
    @Operation(summary = "Create an HTML report template",
            description = "Checks the body (size, placeholder syntax, nothing the sanitiser would remove) and stores it as written.")
    @ApiResponse(responseCode = "201", description = "Created; responseObject is the template.")
    @ApiResponse(responseCode = "400", description = "Validation failed; responseObject.details.fieldErrors and .removed say why.")
    @ApiResponse(responseCode = "409", description = "A template with this product, name and format exists.")
    public ResponseEntity<CommonResponseObject> create(@RequestBody CommonRequestObject request) {
        TemplateConfig template = templateFrom(request);
        if (template.getTemplateName() == null || template.getTemplateName().isBlank()
                || template.getProductName() == null || template.getProductName().isBlank()) {
            throw new IllegalArgumentException(ReportsConstants.ERR_TEMPLATE_MANDATORY_FIELDS);
        }
        return ApiResponseHelper.created(HtmlTemplateApiPaths.MSG_CREATED, templateConfigService.createHtml(template));
    }

    /** Updates an HTML template ({@code id} required; omitted fields keep their value). */
    @PostMapping(HtmlTemplateApiPaths.UPDATE)
    @Operation(summary = "Update an HTML report template")
    @ApiResponse(responseCode = "200", description = "Updated; responseObject is the template.")
    @ApiResponse(responseCode = "400", description = "Validation failed, or the template is not an HTML template.")
    @ApiResponse(responseCode = "404", description = "No such template.")
    public ResponseEntity<CommonResponseObject> update(@RequestBody CommonRequestObject request) {
        TemplateConfig template = templateFrom(request);
        requireId(template.getId(), ReportsConstants.TEMPLATE_ID_REQUIRED_FOR_UPDATE);
        return ApiResponseHelper.ok(HtmlTemplateApiPaths.MSG_UPDATED, templateConfigService.updateHtml(template));
    }

    /** Soft-deletes an HTML template ({@code {"requestObject": {"id": "..."}}}). */
    @PostMapping(HtmlTemplateApiPaths.DELETE)
    @Operation(summary = "Delete an HTML report template")
    @ApiResponse(responseCode = "200", description = "Deleted; responseObject is the template.")
    @ApiResponse(responseCode = "400", description = "The template is not an HTML template.")
    @ApiResponse(responseCode = "404", description = "No such template.")
    public ResponseEntity<CommonResponseObject> delete(@RequestBody CommonRequestObject request) {
        TemplateConfig template = templateFrom(request);
        requireId(template.getId(), ReportsConstants.TEMPLATE_ID_REQUIRED_FOR_DELETE);
        return ApiResponseHelper.ok(HtmlTemplateApiPaths.MSG_DELETED, templateConfigService.deleteHtml(template.getId()));
    }

    /** Renders a template with sample data and returns the PDF (base64) and every finding. Nothing is saved. */
    @PostMapping(HtmlTemplateApiPaths.PREVIEW)
    @Operation(summary = "Validate and preview an HTML report template",
            description = "Fills the template with the given or built-in sample data, sanitises, renders to PDF and "
                    + "returns the PDF as base64 with the warnings (removed constructs, unknown placeholders).")
    @ApiResponse(responseCode = "200", description = "Rendered; responseObject is the preview.")
    @ApiResponse(responseCode = "400", description = "Body missing or too large, bad page setup, too many sample rows, placeholder syntax error.")
    @ApiResponse(responseCode = "422", description = "A render limit was reached (pages, time).")
    @ApiResponse(responseCode = "503", description = "The renderer is busy.")
    public ResponseEntity<CommonResponseObject> preview(@RequestBody CommonRequestObject request) {
        if (request == null || request.getRequestObject() == null) {
            throw new IllegalArgumentException(ReportsConstants.INVALID_REQUEST);
        }
        HtmlPreviewRequest preview = RequestMapperUtil.map(request, HtmlPreviewRequest.class);
        return ApiResponseHelper.ok(HtmlTemplateApiPaths.MSG_PREVIEWED,
                HtmlTemplateWebMapper.toResponse(htmlTemplates.preview(HtmlTemplateWebMapper.toCommand(preview))));
    }

    /** The starter template, the placeholder reference, fonts, page options and limits for the editor. */
    @GetMapping(HtmlTemplateApiPaths.STARTER)
    @Operation(summary = "Starter template and placeholder reference for HTML report templates")
    @ApiResponse(responseCode = "200", description = "responseObject is the guide.")
    public ResponseEntity<CommonResponseObject> starter() {
        return ApiResponseHelper.ok(HtmlTemplateApiPaths.MSG_GUIDE, htmlTemplates.guide());
    }

    private static TemplateConfig templateFrom(CommonRequestObject request) {
        if (request == null || request.getRequestObject() == null) {
            throw new IllegalArgumentException(ReportsConstants.INVALID_REQUEST);
        }
        return RequestMapperUtil.map(request, TemplateConfig.class);
    }

    private static void requireId(String id, String message) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException(message);
        }
    }
}
