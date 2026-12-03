package com.railcab.train.webview;

/** Fixed values of the payment web view pages. */
final class WebviewConstants {

    private WebviewConstants() {
    }

    /** Content-Security-Policy of every web view result page: nothing loads, inline styles only, never framed. */
    static final String RESULT_CSP = "default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'";
    static final String MSG_LINK_NOT_VALID = "This link is not valid.";
}
