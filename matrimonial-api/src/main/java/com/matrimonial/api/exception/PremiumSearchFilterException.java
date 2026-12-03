package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class PremiumSearchFilterException extends ApiException {
    public PremiumSearchFilterException() {
        super(HttpStatus.CONFLICT, "PREMIUM_SEARCH_FILTER",
                "Height, marital status, and income filters require an active subscription");
    }
}
