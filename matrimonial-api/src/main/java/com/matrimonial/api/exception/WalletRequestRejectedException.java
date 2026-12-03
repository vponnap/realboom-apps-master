package com.matrimonial.api.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * The wallet answered a 4xx that the caller does not map itself (INSUFFICIENT_BALANCE is mapped to
 * INSUFFICIENT_CREDITS). The wallet's own code is kept for callers and logs; the client sees WALLET_REQUEST_REJECTED.
 */
@Getter
public class WalletRequestRejectedException extends ApiException {

    public static final String ERROR_CODE = "WALLET_REQUEST_REJECTED";

    private final int walletStatus;
    private final String walletErrorCode;

    public WalletRequestRejectedException(int walletStatus, String walletErrorCode, String walletMessage) {
        super(HttpStatus.CONFLICT, ERROR_CODE,
                "The wallet refused this request" + (walletMessage == null ? "" : ": " + walletMessage));
        this.walletStatus = walletStatus;
        this.walletErrorCode = walletErrorCode;
    }
}
