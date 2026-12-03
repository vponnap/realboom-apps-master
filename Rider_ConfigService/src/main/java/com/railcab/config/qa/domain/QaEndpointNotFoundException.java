package com.railcab.config.qa.domain;

/** No endpoint of the inventory has the requested id. */
public class QaEndpointNotFoundException extends RuntimeException {

    public QaEndpointNotFoundException() {
        super(QaConstants.MESSAGE_ENDPOINT_NOT_FOUND);
    }
}
