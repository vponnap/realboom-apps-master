package com.railcab.ims.common;

import org.springframework.http.HttpStatus;

/** §9.4 404 not-found — object does not exist, or exists outside scope (indistinguishable by design). */
public class NotFoundException extends ImsException {
    public NotFoundException(String message) {
        super(message);
    }

    @Override
    public HttpStatus status() {
        return HttpStatus.NOT_FOUND;
    }

    @Override
    public String type() {
        return "not-found";
    }
}
