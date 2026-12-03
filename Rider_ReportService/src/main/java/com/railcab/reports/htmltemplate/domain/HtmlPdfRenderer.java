package com.railcab.reports.htmltemplate.domain;

/**
 * Port: renders sanitised HTML to PDF with the bundled fonts and no access to any external or file resource.
 */
public interface HtmlPdfRenderer {

    /**
     * @param sanitisedHtml HTML that has been through {@link HtmlSanitiser}
     * @param pageSetup     default page size and orientation
     * @param maxPages      the most pages the PDF may have
     * @return the PDF
     * @throws HtmlTemplateLimitException  when the PDF would exceed {@code maxPages}
     * @throws HtmlTemplateRenderException when the engine fails
     */
    RenderedPdf render(String sanitisedHtml, PageSetup pageSetup, int maxPages);
}
