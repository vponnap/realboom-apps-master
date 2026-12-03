package com.railcab.train.webview;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class WebviewHtmlTest {

    private static final String EVIL = "\"><script>alert(1)</script><x y='";

    @Test
    void everyDynamicValueOfTheHandoffPageIsEscaped() {
        WebviewHtml.HandoffPage page = new WebviewHtml.HandoffPage(
                "https://irctc.example/wsap?x=1&y=2", EVIL, "TXN" + EVIL, "https://svc/return?sig=a&b=" + EVIL,
                "12345" + EVIL, "3A" + EVIL, "NDLS" + EVIL, "BCT" + EVIL);

        String html = WebviewHtml.handoff(page, "nonce123");

        assertThat(html).doesNotContain("<script>alert(1)</script>");
        assertThat(html).doesNotContain("\"><script");
        assertThat(html).doesNotContain("<x y=");
        assertThat(html).contains("&lt;script&gt;alert(1)&lt;/script&gt;");
        assertThat(html).contains("action=\"https://irctc.example/wsap?x=1&amp;y=2\"");
        // The only scripts in the page are the nonce'd one we wrote.
        assertThat(html.split("<script", -1)).hasSize(2);
        assertThat(html).contains("<script nonce=\"nonce123\">");
        assertThat(html).contains("<style nonce=\"nonce123\">");
    }

    @Test
    void handoffFormPostsHiddenFieldsWithoutInlineStyleAttributes() {
        String html = WebviewHtml.handoff(new WebviewHtml.HandoffPage("https://irctc.example/login", "login1", "TXN12345678",
                "https://svc/r", "12345", "SL", "A", "B"), "n");
        assertThat(html).contains("name=\"wsloginId\" value=\"login1\"");
        assertThat(html).contains("name=\"wsTxnId\" value=\"TXN12345678\"");
        assertThat(html).contains("name=\"wsReturnUrl\" value=\"https://svc/r\"");
        assertThat(html).doesNotContain(" style=\"");
    }

    @Test
    void cspRestrictsEverythingExceptNoncedInlineAndTheIrctcFormTarget() {
        String csp = WebviewHtml.handoffCsp("https://irctc.example:8443/path/login?q=1", "abc");
        assertThat(csp).startsWith("default-src 'none'");
        assertThat(csp).contains("form-action https://irctc.example:8443;");
        assertThat(csp).contains("script-src 'nonce-abc'").contains("style-src 'nonce-abc'");
        assertThat(csp).doesNotContain("*");
    }

    @Test
    void messagePageEscapesHeadingAndText() {
        String html = WebviewHtml.message("<b>h</b>", "<img src=x onerror=alert(1)>", 8);
        assertThat(html).doesNotContain("<b>h</b>").doesNotContain("<img");
        assertThat(html).contains("&lt;b&gt;h&lt;/b&gt;");
        assertThat(html).contains("http-equiv=\"refresh\" content=\"8\"");
    }

    @Test
    void resultPageEscapesPnrAndKeepsThePayloadInertInsideTheJsonBlock() {
        String payload = "{\"irctc_status\":\"SUCCESS\",\"booking_response\":{\"x\":\"</script><script>alert(1)</script>&\"}}";
        String html = WebviewHtml.result("SUCCESS", "<PNR>", payload);

        assertThat(html).contains("PNR: <strong>&lt;PNR&gt;</strong>");
        assertThat(html).doesNotContain("</script><script>alert(1)");
        assertThat(html).contains("\\u003c/script\\u003e\\u003cscript\\u003ealert(1)\\u003c/script\\u003e\\u0026");
        assertThat(html).contains("id=\"booking-data\"");
    }

    @Test
    void resultPageMessagesForFailedAndPending() {
        assertThat(WebviewHtml.result("FAILED", null, "{}")).contains("could not be completed");
        assertThat(WebviewHtml.result("PENDING", null, "{}")).contains("being confirmed");
    }
}
