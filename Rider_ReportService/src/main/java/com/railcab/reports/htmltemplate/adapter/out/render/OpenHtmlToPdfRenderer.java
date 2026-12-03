package com.railcab.reports.htmltemplate.adapter.out.render;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.EnumSet;
import java.util.Locale;

import org.jsoup.Jsoup;
import org.jsoup.helper.W3CDom;
import org.jsoup.nodes.DataNode;
import org.jsoup.nodes.Document;

import com.openhtmltopdf.bidi.support.ICUBidiReorderer;
import com.openhtmltopdf.bidi.support.ICUBidiSplitter;
import com.openhtmltopdf.bidi.support.ICUBreakers;
import com.openhtmltopdf.outputdevice.helper.BaseRendererBuilder;
import com.openhtmltopdf.outputdevice.helper.ExternalResourceControlPriority;
import com.openhtmltopdf.pdfboxout.PdfBoxRenderer;
import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.openhtmltopdf.slf4j.Slf4jLogger;
import com.openhtmltopdf.util.XRLog;
import com.railcab.reports.htmltemplate.domain.BundledFontFamilies;
import com.railcab.reports.htmltemplate.domain.DataUriPolicy;
import com.railcab.reports.htmltemplate.domain.HtmlPdfRenderer;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateConstants;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateLimitException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateRenderException;
import com.railcab.reports.htmltemplate.domain.PageSetup;
import com.railcab.reports.htmltemplate.domain.RenderedPdf;

import lombok.extern.slf4j.Slf4j;

/**
 * {@link HtmlPdfRenderer} on OpenHTMLtoPDF (LGPL, used unmodified) with PDFBox.
 *
 * <ul>
 * <li>The HTML is parsed by jsoup and handed over as a DOM, so the engine's XML parser never sees the input (no
 * entities, no DTDs: XXE-safe).</li>
 * <li>{@link ResourceGuard} refuses every external, relative and file resource; only allowed data: images load.</li>
 * <li>The bundled Noto fonts are registered by family name and as fallbacks; ICU bidi/shaping is on for Arabic.</li>
 * <li>The page count is checked after layout and before the PDF is written.</li>
 * </ul>
 * A default style sheet (page size from the template's paper size and orientation, the Noto font list) is placed
 * before the template's own styles, so the template can override it.
 */
@Slf4j
public class OpenHtmlToPdfRenderer implements HtmlPdfRenderer {

    /** Base URI of every document: an opaque URN, so relative references resolve to nothing loadable. */
    static final String BASE_URI = "urn:railcab:report-template/";
    private static final String DEFAULT_MARGIN = "15mm";
    private static final String DEFAULT_FONT_SIZE = "10pt";
    private static final String PRODUCER = "RailCab Reports";
    private static final String[] GUARDED_PROTOCOLS = {"http", "https", "file", "jar", "ftp", "ftps", "classpath",
            "mailto", "gopher", "ldap", "sftp", "smb", "nfs", "netdoc", "jrt"};

    static {
        XRLog.setLoggerImpl(new Slf4jLogger());
    }

    private final BundledFonts fonts;
    private final ResourceGuard guard;

    /**
     * @param fonts         fonts to embed
     * @param dataUriPolicy data: images that may load
     */
    public OpenHtmlToPdfRenderer(BundledFonts fonts, DataUriPolicy dataUriPolicy) {
        this(fonts, dataUriPolicy, (uri, channel) -> log.warn("Refused template resource via {}: {}", channel,
                abbreviate(uri)));
    }

    OpenHtmlToPdfRenderer(BundledFonts fonts, DataUriPolicy dataUriPolicy, ResourceGuard.RefusalListener listener) {
        this.fonts = fonts;
        this.guard = new ResourceGuard(dataUriPolicy, listener);
    }

    @Override
    public RenderedPdf render(String sanitisedHtml, PageSetup pageSetup, int maxPages) {
        Document document = Jsoup.parse(sanitisedHtml == null ? "" : sanitisedHtml, BASE_URI);
        document.head().prependElement("style").appendChild(new DataNode(defaultCss(pageSetup)));
        org.w3c.dom.Document dom = new W3CDom().fromJsoup(document);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PdfRendererBuilder builder = configuredBuilder(dom, out);
        try (PdfBoxRenderer renderer = builder.buildPdfRenderer()) {
            renderer.layout();
            int pages = renderer.getRootBox().getLayer().getPages().size();
            if (pages > maxPages) {
                throw new HtmlTemplateLimitException(HtmlTemplateLimitException.Limit.PAGES, maxPages,
                        String.format(HtmlTemplateConstants.MSG_PAGE_LIMIT, pages, maxPages));
            }
            renderer.createPDF();
            return new RenderedPdf(out.toByteArray(), pages);
        } catch (HtmlTemplateLimitException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw new HtmlTemplateRenderException(HtmlTemplateConstants.MSG_RENDER_FAILED, ex);
        }
    }

    private PdfRendererBuilder configuredBuilder(org.w3c.dom.Document dom, ByteArrayOutputStream out) {
        PdfRendererBuilder builder = new PdfRendererBuilder();
        builder.useFastMode();
        builder.withProducer(PRODUCER);
        builder.withW3cDocument(dom, BASE_URI);
        builder.useExternalResourceAccessControl(guard, ExternalResourceControlPriority.RUN_BEFORE_RESOLVING_URI);
        builder.useExternalResourceAccessControl(guard, ExternalResourceControlPriority.RUN_AFTER_RESOLVING_URI);
        builder.useHttpStreamImplementation(guard);
        builder.useProtocolsStreamImplementation(guard, GUARDED_PROTOCOLS);
        builder.useUnicodeBidiSplitter(new ICUBidiSplitter.ICUBidiSplitterFactory());
        builder.useUnicodeBidiReorderer(new ICUBidiReorderer());
        builder.useUnicodeLineBreaker(new ICUBreakers.ICULineBreaker(Locale.ROOT));
        builder.defaultTextDirection(BaseRendererBuilder.TextDirection.LTR);
        for (BundledFonts.Face face : fonts.faces()) {
            byte[] bytes = face.bytes();
            builder.useFont(() -> new ByteArrayInputStream(bytes), face.family(), face.weight(),
                    BaseRendererBuilder.FontStyle.NORMAL, true,
                    EnumSet.of(BaseRendererBuilder.FSFontUseCase.DOCUMENT,
                            BaseRendererBuilder.FSFontUseCase.FALLBACK_PRE));
        }
        builder.toStream(out);
        return builder;
    }

    /** The style sheet placed before the template's own styles. */
    static String defaultCss(PageSetup pageSetup) {
        PageSetup setup = pageSetup == null ? PageSetup.DEFAULT : pageSetup;
        return "@page { size: " + setup.cssSize() + "; margin: " + DEFAULT_MARGIN + "; } "
                + "body { font-family: " + BundledFontFamilies.cssFamilyList() + "; font-size: " + DEFAULT_FONT_SIZE + "; }";
    }

    private static String abbreviate(String uri) {
        if (uri == null) {
            return null;
        }
        return uri.length() <= HtmlTemplateConstants.MAX_DETAIL_LENGTH ? uri
                : uri.substring(0, HtmlTemplateConstants.MAX_DETAIL_LENGTH) + "...";
    }
}
