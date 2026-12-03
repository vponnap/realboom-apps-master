package com.railcab.ims.common;

import org.springframework.http.HttpStatus;

/** §9.4 403 out-of-scope — caller lacks permission, or the object is outside their scope. */
public class ForbiddenException extends ImsException {
    public ForbiddenException(String message) {
        super(message);
    }

    @Override
    public HttpStatus status() {
        return HttpStatus.FORBIDDEN;
    }

    @Override
    public String type() {
        return "out-of-scope";
    }
}
