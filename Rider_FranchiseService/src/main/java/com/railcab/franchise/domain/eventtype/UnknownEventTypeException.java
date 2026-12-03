package com.railcab.franchise.domain.eventtype;

import com.railcab.franchise.domain.FranchiseException;

/** An event type the catalog does not know (or has switched off where that matters): 400 {@code UNKNOWN_EVENT_TYPE}. */
public class UnknownEventTypeException extends FranchiseException {

    private final String eventType;

    public UnknownEventTypeException(String eventType, String message) {
        super(Kind.INVALID, message);
        this.eventType = eventType;
    }

    /** The code that was refused. */
    public String eventType() {
        return eventType;
    }
}
