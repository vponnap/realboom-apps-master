package com.railcab.config.qa.domain;

/** Starting runs from the portal is switched off: HTTP 503 with a clear message. */
public class QaTriggerDisabledException extends RuntimeException {

    public QaTriggerDisabledException() {
        super(QaConstants.MESSAGE_TRIGGER_DISABLED);
    }
}
