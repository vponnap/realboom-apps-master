package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class OpsNotificationNotFoundException extends ApiException {
    public OpsNotificationNotFoundException() {
        super(HttpStatus.NOT_FOUND, "OPS_NOTIFICATION_NOT_FOUND", "Notification not found");
    }
}
