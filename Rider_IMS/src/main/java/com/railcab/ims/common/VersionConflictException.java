package com.railcab.ims.common;

import org.springframework.http.HttpStatus;

/** §9.4 409 version-conflict — optimistic concurrency failure; the current version is returned. */
public class VersionConflictException extends ImsException {
    private final int currentVersion;

    public VersionConflictException(String message, int currentVersion) {
        super(message);
        this.currentVersion = currentVersion;
    }

    public int currentVersion() {
        return currentVersion;
    }

    @Override
    public HttpStatus status() {
        return HttpStatus.CONFLICT;
    }

    @Override
    public String type() {
        return "version-conflict";
    }
}
