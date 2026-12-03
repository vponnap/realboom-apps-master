package com.railcab.wallet.application;

import com.railcab.wallet.domain.WalletDomainException;
import com.railcab.wallet.domain.WalletErrorCode;

/**
 * The client edited an outdated version of a rule or app. Answered 409 with error code VALIDATION_ERROR (the
 * contract has no dedicated code for a version conflict).
 */
public class StaleVersionException extends WalletDomainException {

    /** @param message reason shown to the admin */
    public StaleVersionException(String message) {
        super(WalletErrorCode.VALIDATION_ERROR, message);
    }
}
