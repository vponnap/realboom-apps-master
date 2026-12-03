package com.railcab.train.webview;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

/**
 * The public side of the IRCTC hand-off: the page that sends the user to IRCTC's web view login, and
 * the callback IRCTC returns to. Both are protected by a signature that binds the booking and its
 * one-time nonce, not by a bearer token.
 */
public interface TrainWebviewUseCase {

    /**
     * Renders the hand-off page for a paid booking.
     *
     * @param input booking reference and signature from the link
     * @return the page to send
     */
    PageOutput renderWebview(WebviewInput input);

    /**
     * Handles IRCTC's return. The posted payload is not used: the outcome is asked from IRCTC.
     *
     * @param input booking reference and signature from the return link
     * @return the response to send
     */
    PageOutput handleReturn(ReturnInput input);

    /** Input of {@link #renderWebview}. */
    record WebviewInput(String clientTxnId, String sig) {
    }

    /** Input of {@link #handleReturn}. */
    record ReturnInput(String clientTxnId, String sig) {
    }

    /**
     * A response body with its status and security headers.
     *
     * @param status      HTTP status
     * @param contentType body type
     * @param csp         Content-Security-Policy header value
     * @param body        the HTML or JSON text
     */
    record PageOutput(HttpStatus status, MediaType contentType, String csp, String body) {
    }
}
