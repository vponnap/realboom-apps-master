package com.railcab.reports.htmltemplate.domain;

/**
 * A rendered PDF.
 *
 * @param bytes     the PDF file
 * @param pageCount number of pages
 */
public record RenderedPdf(byte[] bytes, int pageCount) {
}
