package com.railcab.reports.generation.reportformats;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.htmltemplate.application.HtmlTemplateApplicationService;
import com.railcab.reports.htmltemplate.application.HtmlTemplateResolver;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.generation.reportformats.pdf.PdfGenerator;
import org.springframework.stereotype.Component;

import java.io.OutputStream;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;

/**
 * Writes a report as PDF. When the report selects an HTML template (its {@code htmlTemplateCode}, or a
 * {@code templateCode} that names an HTML template) the PDF is rendered from that template; otherwise the code-built
 * PDF is produced exactly as before ({@link PdfGenerator#writePdf}).
 */
@Component
public class PdfReportFormatWriterStrategy implements ReportFormatWriterStrategy {

    private final PdfGenerator pdfGenerator;
    private final HtmlTemplateResolver htmlTemplateResolver;
    private final HtmlTemplateApplicationService htmlTemplates;

    public PdfReportFormatWriterStrategy(PdfGenerator pdfGenerator, HtmlTemplateResolver htmlTemplateResolver,
            HtmlTemplateApplicationService htmlTemplates) {
        this.pdfGenerator = pdfGenerator;
        this.htmlTemplateResolver = htmlTemplateResolver;
        this.htmlTemplates = htmlTemplates;
    }

    @Override
    public ReportFormatEnum format() {
        return ReportFormatEnum.PDF;
    }

    @Override
    public void write(Iterator<Map<String, Object>> iterator,
                      OutputStream outputStream,
                      ReportSpec spec,
                      String aesKey,
                      String filename) {
        Optional<TemplateConfig> htmlTemplate = htmlTemplateResolver.resolveForPdf(spec);
        if (htmlTemplate.isPresent()) {
            htmlTemplates.renderReport(htmlTemplate.get(), iterator, spec, outputStream);
            return;
        }
        pdfGenerator.writePdf(null, iterator, outputStream, spec, aesKey);
    }
}
