package com.railcab.train.ticket;

import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.railcab.train.common.TrainException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/**
 * Converts the ERS XHTML to PDF with openhtmltopdf. The renderer never fetches anything over the
 * network or from the file system: a URI resolver that resolves nothing is installed, so only inline
 * data URIs (the QR code) can load. Fonts are the PDF built-ins plus, when present on the classpath,
 * the bundled fonts under {@code /ticket/fonts/} (needed to print the Hindi lines).
 */
@Component
public class TicketPdfRenderer {
    private static final Logger log = LoggerFactory.getLogger(TicketPdfRenderer.class);

    /**
     * Renders XHTML to a PDF.
     *
     * @param html well-formed XHTML (as produced by {@link TicketHtmlService})
     * @return the PDF bytes
     * @throws TrainException 500 when rendering fails
     */
    public byte[] convertHtmlToPdf(String html) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfRendererBuilder builder = new PdfRendererBuilder();
            builder.useFastMode();
            builder.useUriResolver((baseUri, uri) -> uri != null && uri.startsWith("data:") ? uri : null);
            registerFont(builder, TicketConstants.FONT_LATIN_RESOURCE);
            registerFont(builder, TicketConstants.FONT_DEVANAGARI_RESOURCE);
            builder.withHtmlContent(html, null);
            builder.toStream(out);
            builder.run();
            return out.toByteArray();
        } catch (Exception e) {
            log.error("[ticket] PDF rendering failed: {}", e.getClass().getSimpleName());
            throw new TrainException("Failed to generate ticket PDF", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    private static void registerFont(PdfRendererBuilder builder, String resource) {
        if (TicketPdfRenderer.class.getResource(resource) == null) {
            return;
        }
        builder.useFont(() -> openResource(resource), TicketConstants.FONT_FAMILY, 400,
                BaseRendererBuilder.FontStyle.NORMAL, true);
    }

    private static InputStream openResource(String resource) {
        return TicketPdfRenderer.class.getResourceAsStream(resource);
    }
}
