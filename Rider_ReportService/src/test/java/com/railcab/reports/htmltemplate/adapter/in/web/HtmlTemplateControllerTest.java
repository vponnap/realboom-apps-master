package com.railcab.reports.htmltemplate.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.railcab.reports.archival.service.ArchivalSearchService;
import com.railcab.reports.configuration.security.RateLimitService;
import com.railcab.reports.configuration.security.RateLimitingProperties;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.htmltemplate.application.HtmlPreviewCommand;
import com.railcab.reports.htmltemplate.application.HtmlPreviewResult;
import com.railcab.reports.htmltemplate.application.HtmlTemplateApplicationService;
import com.railcab.reports.htmltemplate.application.HtmlTemplateGuide;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateConstants;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateFieldError;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateLimitException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateRenderException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateValidationException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateVariables;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarning;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarningCode;
import com.railcab.reports.htmltemplate.domain.TemplateKindMismatchException;
import com.railcab.reports.setup.audit.service.AuditLogService;
import com.railcab.reports.setup.templateconfig.controller.TemplateConfigController;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.model.TemplateKind;
import com.railcab.reports.setup.templateconfig.service.TemplateConfigService;

/**
 * Web slice for the HTML-template endpoints and the existing template endpoints they sit next to (the existing ones
 * must answer STYLE templates exactly as before, plus the additive {@code templateKind}).
 */
@WebMvcTest({ HtmlTemplateController.class, TemplateConfigController.class })
@AutoConfigureMockMvc(addFilters = false)
@org.springframework.context.annotation.Import(com.railcab.reports.TestSecurityBeans.class)
class HtmlTemplateControllerTest {

    private static final String BASE = "/api/v1/reports/template-config";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TemplateConfigService templateConfigService;
    @MockBean
    private HtmlTemplateApplicationService htmlTemplates;
    @MockBean
    private ArchivalSearchService archivalSearchService;
    @MockBean
    private AuditLogService auditLogService;
    @MockBean
    private RateLimitService rateLimitService;
    @MockBean
    private RateLimitingProperties rateLimitingProperties;

    private static TemplateConfig htmlTemplate() {
        TemplateConfig template = new TemplateConfig();
        template.setId("t-1");
        template.setTemplateName("Ride summary");
        template.setProductName("RIDES");
        template.setReportFormat(ReportFormatEnum.PDF);
        template.setTemplateKind(TemplateKind.HTML);
        template.setHtmlBody("<p>{{reportName}}</p>");
        template.setHtmlBodySha256("abc");
        template.setHtmlBodyBytes(22);
        template.setHtmlWarnings(List.of());
        template.setPaperSize("A4");
        template.setOrientation("PORTRAIT");
        template.setVersion(1);
        return template;
    }

    private static TemplateConfig styleTemplate() {
        TemplateConfig template = new TemplateConfig();
        template.setId("s-1");
        template.setTemplateName("Default PDF");
        template.setProductName("RIDES");
        template.setReportFormat(ReportFormatEnum.PDF);
        template.setFontFamily("Helvetica");
        template.setPaperSize("A4");
        template.setHeaderBgColor("#EEEEEE");
        return template;
    }

    @Test
    void createReturns201WithTheHtmlFields() throws Exception {
        when(templateConfigService.createHtml(any())).thenReturn(htmlTemplate());

        mockMvc.perform(post(BASE + "/html/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"productName\":\"RIDES\",\"templateName\":\"Ride summary\","
                        + "\"description\":\"Ride summary as HTML\",\"htmlBody\":\"<p>{{reportName}}</p>\"}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.responseObject.templateKind").value("HTML"))
                .andExpect(jsonPath("$.responseObject.htmlBody").value("<p>{{reportName}}</p>"))
                .andExpect(jsonPath("$.responseObject.htmlBodySha256").value("abc"))
                .andExpect(jsonPath("$.responseObject.htmlBodyBytes").value(22));
        ArgumentCaptor<TemplateConfig> captor = ArgumentCaptor.forClass(TemplateConfig.class);
        verify(templateConfigService).createHtml(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getHtmlBody()).isEqualTo("<p>{{reportName}}</p>");
    }

    @Test
    void createWithoutNameOrProductIsABadRequest() throws Exception {
        mockMvc.perform(post(BASE + "/html/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"htmlBody\":\"<p/>\"}}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(BASE + "/html/create").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verify(templateConfigService, never()).createHtml(any());
    }

    @Test
    void validationFailureUsesTheStandardEnvelopeWithFieldErrorsAndRemovedConstructs() throws Exception {
        when(templateConfigService.createHtml(any())).thenThrow(new HtmlTemplateValidationException(
                List.of(new HtmlTemplateFieldError("htmlBody", "The template contains 1 construct(s) that are not allowed")),
                List.of(new HtmlTemplateWarning(HtmlTemplateWarningCode.REMOVED_ELEMENT, "removed", "<script>"))));

        mockMvc.perform(post(BASE + "/html/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"productName\":\"RIDES\",\"templateName\":\"Bad\",\"htmlBody\":\"<script>x</script>\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.statusCode").value(400))
                .andExpect(jsonPath("$.message").value("The template contains 1 construct(s) that are not allowed"))
                .andExpect(jsonPath("$.responseObject.code").value("HTML_TEMPLATE_INVALID"))
                .andExpect(jsonPath("$.responseObject.details.fieldErrors[0].field").value("htmlBody"))
                .andExpect(jsonPath("$.responseObject.details.removed[0].code").value("REMOVED_ELEMENT"))
                .andExpect(jsonPath("$.responseObject.details.removed[0].detail").value("<script>"));
    }

    @Test
    void updateAndDeleteNeedAnIdAndReturnTheTemplate() throws Exception {
        when(templateConfigService.updateHtml(any())).thenReturn(htmlTemplate());
        when(templateConfigService.deleteHtml("t-1")).thenReturn(htmlTemplate());

        mockMvc.perform(post(BASE + "/html/update").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"id\":\"t-1\",\"htmlBody\":\"<p>x</p>\"}}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.responseObject.id").value("t-1"));
        mockMvc.perform(post(BASE + "/html/delete").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"id\":\"t-1\"}}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.message").value("HTML template deleted successfully"));
        mockMvc.perform(post(BASE + "/html/update").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"htmlBody\":\"<p>x</p>\"}}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post(BASE + "/html/delete").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{}}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void htmlEndpointsOnAStyleTemplateNameTheProblem() throws Exception {
        when(templateConfigService.updateHtml(any()))
                .thenThrow(new TemplateKindMismatchException("Template s-1 is not an HTML template."));

        mockMvc.perform(post(BASE + "/html/update").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"id\":\"s-1\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.responseObject.code").value("TEMPLATE_KIND_MISMATCH"))
                .andExpect(jsonPath("$.message").value("Template s-1 is not an HTML template."));
    }

    @Test
    void previewReturnsTheBase64PdfPagesAndWarnings() throws Exception {
        byte[] pdf = "%PDF-1.7 test".getBytes();
        when(htmlTemplates.preview(any())).thenReturn(new HtmlPreviewResult(pdf, 2,
                List.of(new HtmlTemplateWarning(HtmlTemplateWarningCode.UNKNOWN_PLACEHOLDER, "unknown", "foo")), true));

        mockMvc.perform(post(BASE + "/html/preview").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"htmlBody\":\"<p>{{foo}}</p>\",\"paperSize\":\"A5\",\"sampleData\":"
                        + "{\"reportName\":\"S\",\"columns\":[{\"key\":\"a\",\"label\":\"A\"}],\"rows\":[{\"a\":\"1\"}],"
                        + "\"parameters\":[{\"name\":\"p\",\"operator\":\"=\",\"value\":\"v\"}],"
                        + "\"customFields\":[{\"name\":\"c\",\"label\":\"C\"}]}}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.contentType").value("application/pdf"))
                .andExpect(jsonPath("$.responseObject.pdfBase64").value(java.util.Base64.getEncoder().encodeToString(pdf)))
                .andExpect(jsonPath("$.responseObject.sizeBytes").value(pdf.length))
                .andExpect(jsonPath("$.responseObject.pageCount").value(2))
                .andExpect(jsonPath("$.responseObject.saveable").value(true))
                .andExpect(jsonPath("$.responseObject.warnings[0].code").value("UNKNOWN_PLACEHOLDER"))
                .andExpect(jsonPath("$.responseObject.warnings[0].removal").value(false))
                .andExpect(jsonPath("$.responseObject.warnings[0].detail").value("foo"));
        ArgumentCaptor<HtmlPreviewCommand> captor = ArgumentCaptor.forClass(HtmlPreviewCommand.class);
        verify(htmlTemplates).preview(captor.capture());
        HtmlPreviewCommand command = captor.getValue();
        org.assertj.core.api.Assertions.assertThat(command.paperSize()).isEqualTo("A5");
        org.assertj.core.api.Assertions.assertThat(command.sampleData().columns()).hasSize(1);
        org.assertj.core.api.Assertions.assertThat(command.sampleData().parameters().get(0).operator()).isEqualTo("=");
        org.assertj.core.api.Assertions.assertThat(command.sampleData().customFields().get(0).label()).isEqualTo("C");
    }

    @Test
    void previewWithoutSampleDataPassesNoneAndMapsLimitsAndBusyRenderer() throws Exception {
        when(htmlTemplates.preview(any()))
                .thenThrow(new HtmlTemplateLimitException(HtmlTemplateLimitException.Limit.PAGES, 500, "too many pages"))
                .thenThrow(new HtmlTemplateRenderException(HtmlTemplateConstants.MSG_RENDER_BUSY, null, true))
                .thenThrow(new HtmlTemplateRenderException(HtmlTemplateConstants.MSG_RENDER_FAILED,
                        new IllegalStateException("internal detail")));
        String body = "{\"requestObject\":{\"htmlBody\":\"<p>x</p>\"}}";

        mockMvc.perform(post(BASE + "/html/preview").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.responseObject.code").value("HTML_TEMPLATE_LIMIT"))
                .andExpect(jsonPath("$.responseObject.details.limit").value("PAGES"));
        mockMvc.perform(post(BASE + "/html/preview").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.responseObject.code").value("HTML_TEMPLATE_RENDER_BUSY"));
        mockMvc.perform(post(BASE + "/html/preview").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(HtmlTemplateConstants.MSG_RENDER_FAILED));
        mockMvc.perform(post(BASE + "/html/preview").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        ArgumentCaptor<HtmlPreviewCommand> captor = ArgumentCaptor.forClass(HtmlPreviewCommand.class);
        verify(htmlTemplates, org.mockito.Mockito.atLeastOnce()).preview(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().sampleData()).isNull();
    }

    @Test
    void starterReturnsTheGuide() throws Exception {
        when(htmlTemplates.guide()).thenReturn(new HtmlTemplateGuide("<html></html>", HtmlTemplateVariables.REFERENCE,
                List.of("Noto Sans"), HtmlTemplateConstants.PAPER_SIZES, HtmlTemplateConstants.ORIENTATIONS, 262144, 5000,
                200, 500, 524288));

        mockMvc.perform(get(BASE + "/html/starter"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.starterHtml").value("<html></html>"))
                .andExpect(jsonPath("$.responseObject.variables[0].name").value("reportName"))
                .andExpect(jsonPath("$.responseObject.maxBodyBytes").value(262144))
                .andExpect(jsonPath("$.responseObject.paperSizes[1]").value("A4"));
    }

    @Test
    void existingInquiryAnswersAStyleTemplateAsBeforePlusTheAdditiveKind() throws Exception {
        when(templateConfigService.getById("s-1")).thenReturn(styleTemplate());

        mockMvc.perform(post(BASE + "/inq").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"id\":\"s-1\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.templateName").value("Default PDF"))
                .andExpect(jsonPath("$.responseObject.fontFamily").value("Helvetica"))
                .andExpect(jsonPath("$.responseObject.headerBgColor").value("#EEEEEE"))
                .andExpect(jsonPath("$.responseObject.templateKind").value("STYLE"))
                .andExpect(jsonPath("$.responseObject.htmlBody").doesNotExist())
                .andExpect(jsonPath("$.responseObject.htmlBodySha256").doesNotExist());
    }

    @Test
    void existingListStillWorksAndStyleCreateIsUnchanged() throws Exception {
        when(templateConfigService.getAll(any())).thenReturn(new PageImpl<>(List.of(styleTemplate()), PageRequest.of(0, 20), 1));
        when(templateConfigService.create(any())).thenReturn(styleTemplate());

        mockMvc.perform(post(BASE + "/getAll").contentType(MediaType.APPLICATION_JSON).content("{\"page\":0,\"size\":20}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseObject.content[0].templateKind").value("STYLE"))
                .andExpect(jsonPath("$.responseObject.content[0].paperSize").value("A4"));
        mockMvc.perform(post(BASE + "/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"templateName\":\"Default PDF\",\"productName\":\"RIDES\",\"reportFormat\":\"PDF\"}}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.responseObject.templateName").value("Default PDF"));
    }

    @Test
    void existingCreateRefusesAnHtmlTemplateWithAPointerToTheHtmlEndpoint() throws Exception {
        when(templateConfigService.create(any()))
                .thenThrow(new TemplateKindMismatchException(HtmlTemplateConstants.MSG_KIND_MISMATCH_CREATE));

        mockMvc.perform(post(BASE + "/create").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestObject\":{\"templateName\":\"X\",\"productName\":\"RIDES\",\"templateKind\":\"HTML\"}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.responseObject.code").value("TEMPLATE_KIND_MISMATCH"))
                .andExpect(jsonPath("$.message").value(HtmlTemplateConstants.MSG_KIND_MISMATCH_CREATE));
        verify(templateConfigService).create(any());
        verify(templateConfigService, never()).createHtml(eq(null));
    }
}
