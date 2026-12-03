package com.railcab.reports.htmltemplate.adapter.out.render;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.railcab.reports.htmltemplate.domain.DataUriPolicy;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateLimitException;
import com.railcab.reports.htmltemplate.domain.PageSetup;
import com.railcab.reports.htmltemplate.domain.RenderedPdf;

/**
 * Renders real PDFs (no network: every external reference must be refused). A PDF cannot be inspected visually here,
 * so the checks are: the bytes are a valid PDF, the page count is right, the bundled fonts are embedded, and the text
 * (Latin, Hindi, Telugu) can be extracted again with PDFBox.
 */
class OpenHtmlToPdfRendererTest {

    private static final String PNG = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";

    private static BundledFonts fonts;

    private final List<String> refused = Collections.synchronizedList(new ArrayList<>());
    private final OpenHtmlToPdfRenderer renderer = new OpenHtmlToPdfRenderer(fonts, new DataUriPolicy(64 * 1024),
            (uri, channel) -> refused.add(uri));

    @BeforeAll
    static void loadFonts() {
        fonts = BundledFonts.load();
    }

    private static String text(byte[] pdf) throws IOException {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }

    private static Set<String> fontNames(byte[] pdf) throws IOException {
        Set<String> names = new HashSet<>();
        try (PDDocument document = Loader.loadPDF(pdf)) {
            for (PDPage page : document.getPages()) {
                PDResources resources = page.getResources();
                for (COSName name : resources.getFontNames()) {
                    names.add(resources.getFont(name).getName());
                }
            }
        }
        return names;
    }

    @Test
    void rendersAValidPdfWithExtractableLatinHindiAndTeluguText() throws IOException {
        RenderedPdf pdf = renderer.render("<html><body><h1>Ride report</h1>"
                + "<p>Customer: Asha Rao</p><p>कमल नमक</p><p>ग्राहक राहुल दिल्ली</p><p>కస్టమర్ హైదరాబాద్</p>"
                + "<p dir='rtl'>سارة أحمد</p><p>சென்னை ಮೈಸೂರು കൊച്ചി</p></body></html>", PageSetup.DEFAULT, 10);

        assertThat(new String(pdf.bytes(), 0, 5)).isEqualTo("%PDF-");
        assertThat(pdf.pageCount()).isEqualTo(1);
        try (PDDocument document = Loader.loadPDF(pdf.bytes())) {
            assertThat(document.getNumberOfPages()).isEqualTo(1);
        }
        String text = text(pdf.bytes());
        // Hindi words without conjuncts extract exactly. Conjuncts and pre-base vowel signs are shaped by PDFBox's
        // Devanagari GSUB support, and the ligature glyphs then do not map back to the original characters, so they
        // are not asserted here. Telugu is not shaped (glyph per character) and extracts exactly.
        assertThat(text).contains("Ride report", "Asha Rao", "कमल नमक", "హైదరాబాద్");
        assertThat(fontNames(pdf.bytes())).anyMatch(n -> n.contains("NotoSans-"))
                .anyMatch(n -> n.contains("NotoSansDevanagari")).anyMatch(n -> n.contains("NotoSansTelugu"))
                .anyMatch(n -> n.contains("NotoSansArabic"));
        assertThat(refused).isEmpty();
    }

    @Test
    void countsPagesAndHonoursThePageSetup() throws IOException {
        String html = "<div style='page-break-after: always'>1</div><div style='page-break-after: always'>2</div><div>3</div>";

        RenderedPdf pdf = renderer.render(html, PageSetup.of("A4", "LANDSCAPE"), 10);

        assertThat(pdf.pageCount()).isEqualTo(3);
        try (PDDocument document = Loader.loadPDF(pdf.bytes())) {
            assertThat(document.getNumberOfPages()).isEqualTo(3);
            PDPage first = document.getPage(0);
            assertThat(first.getMediaBox().getWidth()).isGreaterThan(first.getMediaBox().getHeight());
        }
    }

    @Test
    void refusesToWriteAPdfWithMorePagesThanAllowed() {
        String html = "<div style='page-break-after: always'>1</div><div style='page-break-after: always'>2</div><div>3</div>";

        assertThatThrownBy(() -> renderer.render(html, PageSetup.DEFAULT, 2))
                .isInstanceOf(HtmlTemplateLimitException.class)
                .hasMessageContaining("3 pages").hasMessageContaining("limit is 2")
                .satisfies(ex -> assertThat(((HtmlTemplateLimitException) ex).getLimit())
                        .isEqualTo(HtmlTemplateLimitException.Limit.PAGES));
    }

    @Test
    void refusesEveryExternalRelativeAndFileResourceButLoadsDataImages() throws IOException {
        // Deliberately unsanitised: the renderer itself must not reach out even if the sanitiser were bypassed.
        String html = "<html><head><link rel='stylesheet' href='file:///C:/Windows/win.ini'/>"
                + "<style>@import url('http://127.0.0.1:9/a.css'); body { background: url('file:///etc/passwd'); }</style>"
                + "</head><body><img src='http://127.0.0.1:9/x.png'/><img src='https://example.invalid/y.png'/>"
                + "<img src='relative.png'/><img src='ftp://example.invalid/z.gif'/><img src='" + PNG + "'/>"
                + "<p>still renders</p></body></html>";

        RenderedPdf pdf = renderer.render(html, PageSetup.DEFAULT, 10);

        assertThat(text(pdf.bytes())).contains("still renders");
        assertThat(refused).isNotEmpty()
                .noneMatch(uri -> uri != null && uri.startsWith("data:"))
                .anyMatch(uri -> uri != null && uri.contains("127.0.0.1"))
                .anyMatch(uri -> uri != null && uri.contains("relative.png"));
    }

    @Test
    void defaultStyleSheetCarriesPageSizeAndFonts() {
        assertThat(OpenHtmlToPdfRenderer.defaultCss(PageSetup.of("LEGAL", "PORTRAIT")))
                .contains("size: LEGAL portrait").contains("'Noto Sans Telugu'");
        assertThat(OpenHtmlToPdfRenderer.defaultCss(null)).contains("size: A4 portrait");
    }

    @Test
    void resourceGuardOnlyLetsAllowedRasterDataImagesThrough() {
        List<String> seen = new ArrayList<>();
        ResourceGuard guard = new ResourceGuard(new DataUriPolicy(1024), (uri, channel) -> seen.add(channel + ":" + uri));

        assertThat(guard.test(PNG, com.openhtmltopdf.outputdevice.helper.ExternalResourceType.IMAGE_RASTER)).isTrue();
        assertThat(guard.test(PNG, com.openhtmltopdf.outputdevice.helper.ExternalResourceType.CSS)).isFalse();
        assertThat(guard.test("https://x/y.png", com.openhtmltopdf.outputdevice.helper.ExternalResourceType.IMAGE_RASTER))
                .isFalse();
        assertThat(guard.getUrl("file:///etc/passwd").getStream()).isNull();
        assertThat(guard.getUrl("file:///etc/passwd").getReader()).isNull();
        assertThat(seen).contains("stream:file:///etc/passwd", "access-control:https://x/y.png");
    }
}
