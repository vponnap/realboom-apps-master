package com.railcab.ims.common;

import org.springframework.http.HttpStatus;

/** §9.4 423 locked — location frozen for a count (BR-035), or the accounting period is closed (BR-005/BR-050). */
public class LockedException extends ImsException {
    public LockedException(String message) {
        super(message);
    }

    @Override
    public HttpStatus status() {
        return HttpStatus.LOCKED;
    }

    @Override
    public String type() {
        return "locked";
    }
}
