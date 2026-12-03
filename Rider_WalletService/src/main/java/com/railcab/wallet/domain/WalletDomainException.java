package com.railcab.wallet.domain;

/**
 * A business rule refused the request. Carries the contract error code; the web adapter maps the code to the
 * HTTP status and the {@code CommonResponseObject} envelope.
 */
public class WalletDomainException extends RuntimeException {

    private final WalletErrorCode errorCode;

    /**
     * @param errorCode contract error code
     * @param message   human-readable reason (never contains secrets or personal data)
     */
    public WalletDomainException(WalletErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    /**
     * @param errorCode contract error code
     * @param message   human-readable reason
     * @param cause     underlying failure
     */
    public WalletDomainException(WalletErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    /** @return the contract error code */
    public WalletErrorCode errorCode() {
        return errorCode;
    }
}
