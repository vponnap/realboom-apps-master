package com.railcab.reports.htmltemplate.adapter.in.web;

import java.util.Base64;
import java.util.List;

import com.railcab.reports.htmltemplate.application.HtmlPreviewCommand;
import com.railcab.reports.htmltemplate.application.HtmlPreviewResult;
import com.railcab.reports.htmltemplate.application.HtmlSampleData;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateConstants;

/** Maps between the HTML-template web DTOs and the application's commands and results. */
final class HtmlTemplateWebMapper {

    private HtmlTemplateWebMapper() {
    }

    static HtmlPreviewCommand toCommand(HtmlPreviewRequest request) {
        return new HtmlPreviewCommand(request.htmlBody(), request.paperSize(), request.orientation(),
                request.productName(), request.templateName(), request.timeZone(), toSample(request.sampleData()));
    }

    static HtmlPreviewResponse toResponse(HtmlPreviewResult result) {
        return new HtmlPreviewResponse(HtmlTemplateConstants.PDF_CONTENT_TYPE, HtmlTemplateConstants.PREVIEW_FILE_NAME,
                Base64.getEncoder().encodeToString(result.pdf()), result.pdf().length, result.pageCount(),
                result.saveable(), result.warnings().stream().map(HtmlTemplateWarningResponse::of).toList());
    }

    private static HtmlSampleData toSample(HtmlPreviewRequest.SampleData sample) {
        if (sample == null) {
            return null;
        }
        List<HtmlSampleData.Column> columns = sample.columns() == null ? null
                : sample.columns().stream().filter(c -> c != null)
                        .map(c -> new HtmlSampleData.Column(c.key(), c.label())).toList();
        List<HtmlSampleData.Parameter> parameters = sample.parameters() == null ? null
                : sample.parameters().stream().filter(p -> p != null)
                        .map(p -> new HtmlSampleData.Parameter(p.name(), p.operator(), p.value())).toList();
        List<HtmlSampleData.CustomFieldSample> customFields = sample.customFields() == null ? null
                : sample.customFields().stream().filter(f -> f != null)
                        .map(f -> new HtmlSampleData.CustomFieldSample(f.name(), f.label(), f.dataType())).toList();
        return new HtmlSampleData(sample.reportName(), sample.frequency(), sample.fromDate(), sample.toDate(), columns,
                sample.rows(), parameters, customFields, sample.amountKey());
    }
}
