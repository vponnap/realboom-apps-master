package com.railcab.train.booking;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Builds the signed public links of a booking: the web view link given to the app and the return link
 * given to IRCTC. The base URL is {@code railcab.train.public-base-url} and the path under it is
 * {@code railcab.train.public-bookings-path}: behind the API gateway the public path is
 * {@code /api/v1/train/public/bookings/}, not the service's own {@code /api/v1/...}.
 */
@Component
public class BookingLinks {

    private final CallbackSigner signer;
    private final String publicBaseUrl;
    private final String bookingsPath;

    /**
     * @param signer        link signer
     * @param publicBaseUrl public base URL of this service as seen by the app and IRCTC
     */
    @Autowired
    public BookingLinks(CallbackSigner signer, @Value("${railcab.train.public-base-url}") String publicBaseUrl,
                        @Value("${railcab.train.public-bookings-path:" + BookingConstants.PUBLIC_BOOKINGS_PATH + "}")
                        String bookingsPath) {
        this.signer = signer;
        this.publicBaseUrl = publicBaseUrl == null ? "" : publicBaseUrl.replaceAll("/+$", "");
        this.bookingsPath = bookingsPath.endsWith("/") ? bookingsPath : bookingsPath + "/";
    }

    /** Link builder with the service's own path (direct access, tests). */
    public BookingLinks(CallbackSigner signer, String publicBaseUrl) {
        this(signer, publicBaseUrl, BookingConstants.PUBLIC_BOOKINGS_PATH);
    }

    /**
     * @return the signed web view URL for the booking
     */
    public String webviewUrl(String clientTxnId, String nonce) {
        return base(clientTxnId) + "/webview?sig=" + signer.signWebview(clientTxnId, nonce);
    }

    /**
     * @return the signed IRCTC return URL for the booking
     */
    public String returnUrl(String clientTxnId, String nonce) {
        return base(clientTxnId) + "/return?sig=" + signer.signReturn(clientTxnId, nonce);
    }

    private String base(String clientTxnId) {
        // clientTxnId matches [A-Za-z0-9_-]{8,64}: safe in a path without encoding.
        return publicBaseUrl + bookingsPath + clientTxnId;
    }
}
