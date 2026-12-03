package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** The RealBoom wallet could not be reached (timeout, connection error, 5xx); the action did not happen. */
public class WalletUnavailableException extends ApiException {

    public static final String ERROR_CODE = "WALLET_UNAVAILABLE";

    public WalletUnavailableException(String detail, Throwable cause) {
        super(HttpStatus.SERVICE_UNAVAILABLE, ERROR_CODE, "The wallet is temporarily unavailable, please try again");
        if (cause != null) {
            initCause(cause);
        }
        if (detail != null) {
            addSuppressed(new IllegalStateException(detail));
        }
    }
}
