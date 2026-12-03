package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class DailyInterestLimitExceededException extends ApiException {
    public DailyInterestLimitExceededException() {
        super(HttpStatus.CONFLICT, "DAILY_INTEREST_LIMIT_EXCEEDED",
                "You've reached today's free interest limit - use a credit or subscribe to send more");
    }
}
