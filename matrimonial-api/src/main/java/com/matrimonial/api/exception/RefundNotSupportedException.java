package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/**
 * The active gateway has no refund integration in this codebase. Ops-facing, so deliberately
 * untranslated (see CLAUDE.md's i18n scope boundary) - and deliberately explicit about the
 * way forward, since the money can still be sent back from the provider's own dashboard and
 * then recorded here as a MANUAL refund.
 */
public class RefundNotSupportedException extends ApiException {
    public RefundNotSupportedException(String gatewayType) {
        super(HttpStatus.BAD_REQUEST, "REFUND_NOT_SUPPORTED",
                "Refunds through " + gatewayType + " are not integrated. Issue the refund in the provider's "
                        + "dashboard, then record it here as a manual refund.");
    }
}
