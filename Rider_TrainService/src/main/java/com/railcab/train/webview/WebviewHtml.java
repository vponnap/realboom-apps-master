package com.railcab.train.webview;

import org.springframework.web.util.HtmlUtils;

import java.net.URI;

/**
 * Builds the small HTML pages of the web view flow. Every dynamic value is HTML-escaped; the inline
 * script and style carry a per-response CSP nonce, and the form may only be submitted to the IRCTC
 * origin.
 */
public final class WebviewHtml {

    private WebviewHtml() {
    }

    /**
     * Values shown or posted by the hand-off page.
     *
     * @param wsapLoginUrl IRCTC web view login URL the form posts to
     * @param wsloginId    IRCTC login of the booking
     * @param wsTxnId      the booking reference
     * @param wsReturnUrl  signed URL IRCTC returns to
     * @param trainNo      train number (display)
     * @param jClass       class (display)
     * @param fromStn      origin (display)
     * @param toStn        destination (display)
     */
    public record HandoffPage(String wsapLoginUrl, String wsloginId, String wsTxnId, String wsReturnUrl,
                              String trainNo, String jClass, String fromStn, String toStn) {
    }

    /**
     * The Content-Security-Policy of the hand-off page.
     *
     * @param wsapLoginUrl IRCTC login URL (its origin is the only allowed form target)
     * @param nonce        per-response nonce
     * @return the header value
     */
    public static String handoffCsp(String wsapLoginUrl, String nonce) {
        return "default-src 'none'; form-action " + origin(wsapLoginUrl) + "; style-src 'nonce-" + nonce
                + "'; script-src 'nonce-" + nonce + "'; base-uri 'none'; frame-ancestors 'none'";
    }

    /**
     * The scheme://authority of a URL.
     *
     * @param url an absolute URL
     * @return its origin
     */
    public static String origin(String url) {
        URI uri = URI.create(url);
        return uri.getScheme() + "://" + uri.getAuthority();
    }

    /**
     * The page that auto-posts the booking to the IRCTC web view login.
     *
     * @param page  values
     * @param nonce the CSP nonce (must be URL-safe; generated, never user input)
     * @return the HTML
     */
    public static String handoff(HandoffPage page, String nonce) {
        return "<!doctype html>\n"
                + "<html>\n<head>\n"
                + "  <meta charset=\"utf-8\">\n"
                + "  <meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">\n"
                + "  <title>Completing booking...</title>\n"
                + "  <style nonce=\"" + esc(nonce) + "\">\n"
                + "    body{font-family:Arial,sans-serif;text-align:center;padding:40px;background:#f8f9fa}\n"
                + "    .box{background:#fff;border-radius:10px;box-shadow:0 2px 10px rgba(0,0,0,.1);max-width:420px;margin:0 auto;padding:30px}\n"
                + "    .spinner{border:5px solid #f3f3f3;border-top:5px solid #3498db;border-radius:50%;width:48px;height:48px;animation:spin 1s linear infinite;margin:20px auto}\n"
                + "    .meta{font-size:13px;color:#666}\n"
                + "    [hidden]{display:none}\n"
                + "    @keyframes spin{0%{transform:rotate(0)}100%{transform:rotate(360deg)}}\n"
                + "  </style>\n"
                + "</head>\n<body>\n"
                + "  <div class=\"box\">\n"
                + "    <h2>&#9989; Payment verified</h2>\n"
                + "    <p>Redirecting to IRCTC to complete your booking&hellip;</p>\n"
                + "    <div class=\"spinner\"></div>\n"
                + "    <p class=\"meta\">\n"
                + "      Booking ID: " + esc(page.wsTxnId()) + "<br>\n"
                + "      Train: " + esc(page.trainNo()) + " &bull; " + esc(page.jClass()) + " class<br>\n"
                + "      " + esc(page.fromStn()) + " &rarr; " + esc(page.toStn()) + "\n"
                + "    </p>\n"
                + "  </div>\n"
                + "  <form id=\"f\" action=\"" + esc(page.wsapLoginUrl()) + "\" method=\"post\" hidden>\n"
                + "    <input type=\"hidden\" name=\"wsloginId\" value=\"" + esc(page.wsloginId()) + "\">\n"
                + "    <input type=\"hidden\" name=\"wsTxnId\" value=\"" + esc(page.wsTxnId()) + "\">\n"
                + "    <input type=\"hidden\" name=\"wsReturnUrl\" value=\"" + esc(page.wsReturnUrl()) + "\">\n"
                + "    <noscript><button type=\"submit\">Continue to IRCTC</button></noscript>\n"
                + "  </form>\n"
                + "  <script nonce=\"" + esc(nonce) + "\">document.addEventListener('DOMContentLoaded',function(){document.getElementById('f').submit();});</script>\n"
                + "</body>\n</html>";
    }

    /**
     * A plain message page.
     *
     * @param heading   heading text (escaped)
     * @param message   body text (escaped)
     * @param refreshSeconds meta-refresh interval, or 0 for none
     * @return the HTML
     */
    public static String message(String heading, String message, int refreshSeconds) {
        return "<!doctype html><html><head><meta charset=\"utf-8\">"
                + (refreshSeconds > 0 ? "<meta http-equiv=\"refresh\" content=\"" + refreshSeconds + "\">" : "")
                + "<title>" + esc(heading) + "</title></head>"
                + "<body style=\"font-family:Arial;padding:20px;text-align:center\">"
                + "<h3>" + esc(heading) + "</h3><p>" + esc(message) + "</p></body></html>";
    }

    /**
     * The page IRCTC is returned to. The app reads the {@code booking-data} JSON element; the data in it
     * is what the server verified with IRCTC, never what the caller posted.
     *
     * @param status      SUCCESS, FAILED or PENDING
     * @param pnr         PNR when SUCCESS, else null
     * @param payloadJson JSON text of {@code {irctc_status, booking_response}}
     * @return the HTML
     */
    public static String result(String status, String pnr, String payloadJson) {
        String escapedPayload = payloadJson.replace("<", "\\u003c").replace(">", "\\u003e").replace("&", "\\u0026");
        String text;
        if ("SUCCESS".equals(status)) {
            text = "&#9989; Booking confirmed! PNR: <strong>" + (pnr != null ? esc(pnr) : "N/A")
                    + "</strong><br>Please wait, returning to app...";
        } else if ("FAILED".equals(status)) {
            text = "&#10060; Booking could not be completed.";
        } else {
            text = "&#8987; Your booking is being confirmed. Please check the app shortly.";
        }
        return "<!doctype html><html><head><meta charset=\"utf-8\"></head><body>\n"
                + "<script id=\"booking-data\" type=\"application/json\">" + escapedPayload + "</script>\n"
                + "<p style=\"font-family:Arial;padding:20px;text-align:center\">\n  " + text + "\n</p>\n"
                + "</body></html>";
    }

    /** HTML-escapes a value (null becomes empty). */
    static String esc(String value) {
        return value == null ? "" : HtmlUtils.htmlEscape(value);
    }
}
