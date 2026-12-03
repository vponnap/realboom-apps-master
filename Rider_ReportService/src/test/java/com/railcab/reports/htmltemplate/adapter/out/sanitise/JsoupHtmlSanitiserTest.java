package com.railcab.reports.htmltemplate.adapter.out.sanitise;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Base64;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.railcab.reports.htmltemplate.domain.DataUriPolicy;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarning;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarningCode;
import com.railcab.reports.htmltemplate.domain.SanitisedHtml;

class JsoupHtmlSanitiserTest {

    private static final String PNG = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";

    private final JsoupHtmlSanitiser sanitiser = new JsoupHtmlSanitiser(new DataUriPolicy(4096));

    private static List<HtmlTemplateWarningCode> codes(SanitisedHtml result) {
        return result.findings().stream().map(HtmlTemplateWarning::code).toList();
    }

    @Test
    void scriptsFramesObjectsAndFormControlsAreRemovedWithTheirContent() {
        SanitisedHtml result = sanitiser.sanitise("<p>keep</p><script>alert(1)</script><iframe src='https://x'></iframe>"
                + "<object data='x.swf'></object><embed src='x'><form action='https://x'><input name='a'>"
                + "<button>go</button><select><option>1</option></select><textarea>t</textarea></form>"
                + "<svg><script>1</script></svg><noscript>n</noscript><template><p>t</p></template>");

        assertThat(result.html()).contains("<p>keep</p>")
                .doesNotContain("<script", "alert", "<iframe", "<object", "<embed", "<form", "<input", "<button",
                        "<select", "<textarea", "<svg", "<noscript", "<template");
        assertThat(result.removals()).isNotEmpty()
                .allMatch(w -> w.code() == HtmlTemplateWarningCode.REMOVED_ELEMENT);
        assertThat(result.removals()).extracting(HtmlTemplateWarning::detail)
                .contains("<script>", "<iframe>", "<object>", "<embed>", "<form>", "<svg>");
    }

    @Test
    void linkBaseAndMetaRefreshAreRemovedButCharsetMetaStays() {
        SanitisedHtml result = sanitiser.sanitise("<html><head><meta charset='UTF-8'>"
                + "<meta http-equiv='refresh' content='0;url=https://evil'><base href='https://evil/'>"
                + "<link rel='stylesheet' href='https://evil/a.css'></head><body>x</body></html>");

        assertThat(result.html()).contains("charset").doesNotContain("refresh", "<base", "<link", "evil");
        assertThat(result.removals()).extracting(HtmlTemplateWarning::detail).contains("<meta>", "<base>", "<link>");
    }

    @Test
    void eventHandlersAndScriptUrlsAreRemoved() {
        SanitisedHtml result = sanitiser.sanitise("<div onclick='x()' OnMouseOver='y()' class='c'>a</div>"
                + "<a href='javascript:alert(1)'>j</a><a href=' java\tscript:alert(1)'>k</a>"
                + "<span title='vbscript:x'>v</span><img src='x' onerror='alert(1)'>");

        assertThat(result.html()).doesNotContainIgnoringCase("onclick").doesNotContainIgnoringCase("onmouseover")
                .doesNotContain("onerror", "javascript", "vbscript").contains("class=\"c\"");
        assertThat(codes(result)).contains(HtmlTemplateWarningCode.REMOVED_ATTRIBUTE, HtmlTemplateWarningCode.REMOVED_URL);
    }

    @Test
    void everyExternalOrFileReferenceIsRemoved() {
        SanitisedHtml result = sanitiser.sanitise("<a href='https://example.org'>e</a><a href='mailto:a@b.c'>m</a>"
                + "<img src='http://127.0.0.1/x.png'><img src='file:///etc/passwd'><img src='ftp://h/x.gif'>"
                + "<img src='logo.png'><table background='https://x/bg.png'><tr><td>c</td></tr></table>"
                + "<img srcset='https://x/a.png 1x'><blockquote cite='https://x'>q</blockquote>");

        assertThat(result.html()).doesNotContain("example.org", "mailto", "127.0.0.1", "file:", "ftp:", "logo.png",
                "bg.png", "srcset", "https://x");
        assertThat(result.removals()).isNotEmpty().allMatch(w -> w.code() == HtmlTemplateWarningCode.REMOVED_URL);
    }

    @Test
    void allowedConstructsAreKept() {
        String html = "<!DOCTYPE html><html><head><title>T</title><style>@page { size: A4 landscape; } "
                + "td { color: #333; background: url(" + PNG + "); }</style></head><body>"
                + "<h1 class='title' id='top' style='color: red; font-weight: bold'>Hi</h1>"
                + "<table><thead><tr><th colspan='2'>H</th></tr></thead><tbody><tr><td>1</td><td>2</td></tr></tbody></table>"
                + "<a href='#top'>up</a><img src='" + PNG + "' alt='logo' width='10'><ul><li>i</li></ul>"
                + "<p dir='rtl' lang='ar'>مرحبا</p><span class='page-number'></span></body></html>";

        SanitisedHtml result = sanitiser.sanitise(html);

        assertThat(result.removals()).isEmpty();
        assertThat(result.html()).contains("@page { size: A4 landscape; }", "url(\"" + PNG + "\")",
                "style=\"color: red; font-weight: bold\"", "<th colspan=\"2\">", "href=\"#top\"", "src=\"" + PNG + "\"",
                "مرحبا", "<title>T</title>");
    }

    @Test
    void cssImportsFontFacesAndExternalUrlsAreRemoved() {
        SanitisedHtml result = sanitiser.sanitise("<style>@import url('https://evil/a.css'); @import \"b.css\";"
                + "@font-face { font-family: X; src: url(https://evil/x.ttf); } "
                + "body { background-image: url('file:///C:/secret.png'); } p { background: url(img.png) }</style>"
                + "<div style=\"background:url(http://169.254.169.254/latest)\">d</div>");

        assertThat(result.html()).doesNotContain("@import", "@font-face", "evil", "file:", "img.png", "169.254")
                .contains("background-image: none", "background:none");
        assertThat(codes(result)).contains(HtmlTemplateWarningCode.REMOVED_CSS_IMPORT,
                HtmlTemplateWarningCode.REMOVED_FONT_FACE, HtmlTemplateWarningCode.REMOVED_CSS_URL);
    }

    @Test
    void cssExpressionsAndBindingsAreNeutralised() {
        SanitisedHtml result = sanitiser.sanitise("<style>p { width: expression(alert(1)); behavior: url(x.htc); "
                + "-moz-binding: url(x.xml#a); background: image-set('a.png' 1x); }</style>"
                + "<p style='color: javascript:alert(1)'>x</p>");

        assertThat(result.html()).doesNotContain("expression(", "behavior:", "-moz-binding:", "image-set(", "javascript:");
        assertThat(codes(result)).contains(HtmlTemplateWarningCode.REMOVED_CSS_EXPRESSION);
    }

    @Test
    void cssHidingForbiddenConstructsBehindEscapesIsDroppedEntirely() {
        SanitisedHtml result = sanitiser.sanitise("<style>@\\69mport 'https://evil/a.css'; p { color: red }</style>"
                + "<p style='background: u\\72l(https://evil/x.png)'>x</p>");

        assertThat(result.html()).doesNotContain("evil").doesNotContain("color: red");
        assertThat(codes(result)).containsOnly(HtmlTemplateWarningCode.REMOVED_OBFUSCATED_CSS);
        assertThat(CssSanitiser.decodeEscapes("\\2022 \\\"")).isEqualTo("\u2022\"");
    }

    @Test
    void harmlessCssEscapesAreKept() {
        SanitisedHtml result = sanitiser.sanitise("<style>li::before { content: \"\\2022\"; }</style>");

        assertThat(result.removals()).isEmpty();
        assertThat(result.html()).contains("\\2022");
    }

    @Test
    void oversizedOrNonRasterDataImagesAreRemoved() {
        String big = "data:image/png;base64," + Base64.getEncoder().encodeToString(new byte[8192]);
        SanitisedHtml result = sanitiser.sanitise("<img src='" + big + "'><img src='data:image/svg+xml;base64,PHN2Zz4='>"
                + "<div style=\"background: url('" + big + "')\">x</div>");

        assertThat(result.html()).doesNotContain("base64");
        assertThat(result.removals()).isNotEmpty().allMatch(w -> w.code() == HtmlTemplateWarningCode.REMOVED_DATA_URI);
        assertThat(result.removals()).allMatch(w -> w.detail().length() <= 83);
    }

    @Test
    void unknownElementsAreUnwrappedKeepingTheirText() {
        SanitisedHtml result = sanitiser.sanitise("<custom-box><marquee>moving</marquee> text</custom-box>");

        assertThat(result.html()).contains("moving text").doesNotContain("<custom-box", "<marquee");
        assertThat(codes(result)).containsOnly(HtmlTemplateWarningCode.UNWRAPPED_ELEMENT);
    }

    @Test
    void parserRepairsAreReportedAsInformation() {
        SanitisedHtml result = sanitiser.sanitise("<table><tr><td>a</td></tr>stray text</table><p>unclosed");

        assertThat(codes(result)).contains(HtmlTemplateWarningCode.HTML_PARSE_ISSUE);
        assertThat(result.removals()).isEmpty();
    }

    @Test
    void nullAndEmptyInputGiveAnEmptyDocument() {
        assertThat(sanitiser.sanitise(null).html()).contains("<body></body>");
        assertThat(sanitiser.sanitise("").findings()).isEmpty();
    }

    @Test
    void findingsAreDeduplicatedAndCapped() {
        StringBuilder html = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            html.append("<script>").append(i).append("</script><b onclick='x'>b</b>");
        }
        SanitisedHtml result = sanitiser.sanitise(html.toString());

        assertThat(result.html()).doesNotContain("<script");
        assertThat(result.findings()).hasSize(2);
        assertThat(FindingCollector.shorten(null)).isNull();
    }
}
